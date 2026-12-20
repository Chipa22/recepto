package org.aulune.recepto
package adapters
package recipe

import application.recipe.*
import domain.recipe.*
import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.aulune.commons.errors.{ErrorResponse, ErrorStatus}
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.log4cats.slf4j.Slf4jFactory
import java.util.UUID

final class RecipeServiceSuite extends munit.FunSuite:
  private given LoggerFactory[IO] = Slf4jFactory.create[IO]
  private val user = new UUID(0, 1)
  private val other = new UUID(0, 2)
  private val id = new UUID(0, 3)
  private val recipe = Recipe(id, other, RecipeContent("Каша", List("Овёс"), List("Варить"), 10, None))
  private val request = WriteRecipeRequest(" Каша ", List(" Овёс "), List(" Варить "), 10, None)
  private val filters = RecipeFilters(Nil, None, None, None, None, None, Nil)
  private val verifier = new AccessTokenVerifier[IO]:
    def decode(token: String) = IO.pure(Option.when(token == "valid")(user))

  private class Repo extends RecipeRepository[IO]:
    private def unexpected[A]: IO[A] = IO.raiseError(new AssertionError("Unexpected repository call"))
    def create(recipe: Recipe): IO[Unit] = unexpected
    def get(id: UUID): IO[Option[Recipe]] = unexpected
    def update(recipe: Recipe): IO[Boolean] = unexpected
    def delete(id: UUID, user: UUID): IO[Boolean] = unexpected
    def list(user: UUID, collection: Collection, filters: RecipeFilter, limit: Int, offset: Int): IO[List[Recipe]] = unexpected
    def swipe(id: UUID, user: UUID, decision: Swipe): IO[Boolean] = unexpected
    def undo(id: UUID, user: UUID): IO[Unit] = unexpected

  private def service(repo: Repo = new Repo) = new RecipeServiceImpl[IO](repo, verifier)

  private def rejected[A](op: IO[Either[ErrorResponse, A]], reason: RecipeServiceError): Unit =
    val error = op.unsafeRunSync().swap.toOption.getOrElse(fail("Expected rejection"))
    assert(error.details.info.exists(_.reason == reason), error.toString)

  test("invalid credentials reject reads and writes before repository access") {
    val api = service()
    assertEquals(api.get(id, "bad").unsafeRunSync(), Left(Unauthenticated))
    assertEquals(api.create(request, "").unsafeRunSync(), Left(Unauthenticated))
    assertEquals(api.swipe(id, SwipeRequest("right"), "bad").unsafeRunSync(), Left(Unauthenticated))
  }

  test("create binds the author to the token and normalizes content before saving") {
    var saved = Option.empty[Recipe]
    val api = service(new Repo:
      override def create(r: Recipe) = IO { saved = Some(r) }
    )
    val input = request.copy(category = Some(" ЗАВТРАК "), difficulty = Some(" EASY "),
      allergens = Some(List(" Молоко", "молоко ", "Орехи")))
    val result = api.create(input, "valid").unsafeRunSync().toOption.get
    val content = recipe.content.copy(category = Some("завтрак"), difficulty = Some("easy"),
      allergens = Some(List("молоко", "орехи")))
    assertEquals(saved, Some(Recipe(result.id, user, content)))
    assertEquals(result.authorId, user)
    assertEquals(result.allergens, content.allergens)
  }

  test("blank fields and invalid nutrition are rejected on create and update") {
    val api = service()
    List(request.copy(title = "   "), request.copy(ingredients = Nil),
      request.copy(steps = List(" ")), request.copy(calories = Some(-1)),
      request.copy(difficulty = Some("extreme"))).foreach { input =>
      rejected(api.create(input, "valid"), RecipeServiceError.InvalidRecipe)
      rejected(api.update(id, input, "valid"), RecipeServiceError.InvalidRecipe)
    }
  }

  test("cooking time and list size include both boundaries") {
    val c = recipe.content
    assert(c.copy(cookingMinutes = 1).valid)
    assert(c.copy(cookingMinutes = 1440, steps = List.fill(100)("Mix")).valid)
    assert(!c.copy(cookingMinutes = 0).valid)
    assert(!c.copy(cookingMinutes = 1441).valid)
    assert(!c.copy(steps = List.fill(101)("Mix")).valid)
  }

  test("image URLs require HTTPS and a host without credentials") {
    def valid(url: String) = recipe.content.copy(imageUrl = Some(url)).valid
    assert(valid("https://example.com/image.jpg"))
    List("http://example.com/a", "https:///image.jpg", "https://user@example.com/a",
      "not a URL").foreach(url => assert(!valid(url), url))
  }

  test("feed normalizes filters, asks for one extra row and excludes it from the page") {
    val input = filters.copy(ingredient = List(" ОВЁС", "овёс "), category = Some(" Завтрак "),
      excludeAllergen = List("Milk", " MILK "), difficulty = Some(" Easy "))
    val expected = RecipeFilter(List("овёс"), None, None, None, Some("easy"), Some("завтрак"), List("milk"))
    val api = service(new Repo:
      override def list(u: UUID, c: Collection, f: RecipeFilter, n: Int, start: Int) = IO {
        assertEquals((u, c, f, n, start), (user, Collection.Feed, expected, 2, 0))
        List(recipe, recipe.copy(id = new UUID(0, 4)))
      }
    )
    val page = api.feed(input, 1, "valid").unsafeRunSync().toOption.get
    assertEquals(page.recipes.map(_.id), List(id))
    assert(page.hasMore)
  }

  test("favorites and own recipes keep their offsets and do not invent an extra page") {
    var calls = List.empty[(Collection, Int, Int)]
    val api = service(new Repo:
      override def list(u: UUID, c: Collection, f: RecipeFilter, n: Int, start: Int) = IO {
        calls = calls :+ (c, n, start)
        List(recipe)
      }
    )
    assert(!api.favorites(filters, 1, 5, "valid").unsafeRunSync().toOption.get.hasMore)
    assert(!api.mine(filters, 50, 10, "valid").unsafeRunSync().toOption.get.hasMore)
    assertEquals(calls, List((Collection.Favorites, 2, 5), (Collection.Mine, 51, 10)))
  }

  test("inverted calorie range and invalid pagination never query storage") {
    val api = service()
    val invalid = filters.copy(minCalories = Some(201), maxCalories = Some(200))
    rejected(api.feed(invalid, 10, "valid"), RecipeServiceError.InvalidFilter)
    for n <- List(0, 51) do rejected(api.feed(filters, n, "valid"), RecipeServiceError.InvalidPage)
    rejected(api.mine(filters, 1, -1, "valid"), RecipeServiceError.InvalidPage)
  }

  test("both swipe directions and undo use the authenticated user and selected recipe") {
    var calls = List.empty[(UUID, UUID, Option[Swipe])]
    val api = service(new Repo:
      override def swipe(r: UUID, u: UUID, decision: Swipe) = IO {
        calls = calls :+ (r, u, Some(decision))
        true
      }
      override def undo(r: UUID, u: UUID) = IO { calls = calls :+ (r, u, None) }
    )
    for direction <- List("right", "left") do
      assertEquals(api.swipe(id, SwipeRequest(direction), "valid").unsafeRunSync(), Right(()))
    assertEquals(api.undo(id, "valid").unsafeRunSync(), Right(()))
    assertEquals(calls, List((id, user, Some(Swipe.Like)), (id, user, Some(Swipe.Skip)), (id, user, None)))
  }

  test("unknown directions are not treated as skips") {
    rejected(service().swipe(id, SwipeRequest("up"), "valid"), RecipeServiceError.InvalidSwipe)
  }

  test("unavailable recipes return NotFound for the caller") {
    val api = service(new Repo:
      override def delete(r: UUID, u: UUID) = IO.pure(r != id || u != user)
      override def update(r: Recipe) = IO.pure(r.id != id || r.authorId != user)
      override def swipe(r: UUID, u: UUID, decision: Swipe) = IO.pure(false)
    )
    val results = List(api.delete(id, "valid").unsafeRunSync(),
      api.update(id, request, "valid").unsafeRunSync(),
      api.swipe(id, SwipeRequest("left"), "valid").unsafeRunSync())
    results.foreach(result => assertEquals(result.left.map(_.status), Left(ErrorStatus.NotFound)))
  }

  test("repository errors are not exposed to the client") {
    val api = service(new Repo:
      override def get(r: UUID) = IO.raiseError(new RuntimeException("database details"))
    )
    assertEquals(api.get(id, "valid").unsafeRunSync(), Left(Internal))
  }
