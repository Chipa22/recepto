package org.aulune.recepto
package api
package recipe


import application.recipe.*
import CirceCodecs.given
import TapirSchemas.given
import cats.Functor
import cats.syntax.all.given
import org.aulune.commons.errors.ErrorResponse
import org.aulune.commons.errors.adapters.circe.ErrorResponseCodecs.given
import org.aulune.commons.errors.adapters.tapir.ErrorResponseSchemas.given
import org.aulune.commons.errors.adapters.tapir.ErrorStatusCodeMapper
import sttp.tapir.*
import sttp.tapir.json.circe.jsonBody
import sttp.tapir.server.ServerEndpoint
import sttp.model.StatusCode
import java.util.UUID


final class RecipeController[F[_]: Functor](service: RecipeService[F]):
  private val base = endpoint
    .in(auth.bearer[String]())
    .errorOut(statusCode.and(jsonBody[ErrorResponse]))
  private val recipe = "recipes" / path[UUID]("recipe")
  private val limit = query[Int]("limit").default(20)
  private val offset = query[Int]("offset").default(0)
  private val filters = query[List[String]]("ingredient")
    .description("Repeat to require all ingredient substrings.")
    .and(query[Option[Int]]("max_minutes"))
    .and(query[Option[Int]]("min_calories").description("kcal per serving"))
    .and(query[Option[Int]]("max_calories").description("kcal per serving"))
    .and(query[Option[String]]("difficulty").description("easy, medium or hard"))
    .and(query[Option[String]]("category"))
    .and(query[List[String]]("exclude_allergen")
      .description("Repeat to exclude any listed allergen and unlabelled recipes."))
    .mapTo[RecipeFilters]

  private val write = jsonBody[WriteRecipeRequest].example(
    WriteRecipeRequest(
      "Oatmeal",
      List("50 g oats", "200 ml milk"),
      List("Simmer for five minutes."),
      5,
      None,
      Some(320),
      Some("easy"),
      Some("завтрак"),
      Some(List("молоко")),
    ),
  )

  private def respond[A](result: F[Either[ErrorResponse, A]]) =
    result.map(_.leftMap(ErrorStatusCodeMapper.toApiResponse))

  val endpoints: List[ServerEndpoint[Any, F]] = List(
    base.post
      .in("recipes")
      .in(write)
      .out(jsonBody[RecipeResource])
      .tag("Recipes")
      .name("CreateRecipe")
      .summary("Publish a recipe.")
      .serverLogic { case (token, body) =>
        respond(service.create(body, token))
      },
    base.get
      .in(recipe)
      .out(jsonBody[RecipeResource])
      .tag("Recipes")
      .name("GetRecipe")
      .summary("Read a recipe.")
      .serverLogic { case (token, id) => respond(service.get(id, token)) },
    base.put
      .in(recipe)
      .in(write)
      .out(jsonBody[RecipeResource])
      .tag("Recipes")
      .name("UpdateRecipe")
      .summary("Replace your recipe.")
      .serverLogic { case (token, id, body) =>
        respond(service.update(id, body, token))
      },
    base.delete
      .in(recipe)
      .out(statusCode(StatusCode.NoContent))
      .tag("Recipes")
      .name("DeleteRecipe")
      .summary("Delete your recipe and its swipes.")
      .serverLogic { case (token, id) => respond(service.delete(id, token)) },
    base.get
      .in("me" / "recipes")
      .in(filters)
      .in(limit)
      .in(offset)
      .out(jsonBody[RecipePage])
      .tag("Recipes")
      .name("ListMyRecipes")
      .summary("List recipes you published.")
      .serverLogic { case (token, f, n, start) =>
        respond(service.mine(f, n, start, token))
      },
    base.get
      .in("feed")
      .in(filters)
      .in(limit)
      .out(jsonBody[RecipePage])
      .tag("Swipes")
      .name("GetFeed")
      .summary("Get unseen recipes by other authors.")
      .serverLogic { case (token, f, n) => respond(service.feed(f, n, token)) },
    base.get
      .in("favorites")
      .in(filters)
      .in(limit)
      .in(offset)
      .out(jsonBody[RecipePage])
      .tag("Swipes")
      .name("ListFavorites")
      .summary("List your likes, newest first.")
      .serverLogic { case (token, f, n, start) =>
        respond(service.favorites(f, n, start, token))
      },
    base.put
      .in(recipe / "swipe")
      .in(jsonBody[SwipeRequest].example(SwipeRequest("right")))
      .out(statusCode(StatusCode.NoContent))
      .tag("Swipes")
      .name("SetSwipe")
      .summary("Swipe right to like or left to skip.")
      .serverLogic { case (token, id, body) =>
        respond(service.swipe(id, body, token))
      },
    base.delete
      .in(recipe / "swipe")
      .out(statusCode(StatusCode.NoContent))
      .tag("Swipes")
      .name("UndoSwipe")
      .summary("Return the recipe to your feed.")
      .serverLogic { case (token, id) => respond(service.undo(id, token)) },
  )
