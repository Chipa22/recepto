package org.aulune.recepto
package adapters
package recipe


import application.recipe.*
import application.recipe.RecipeServiceError.*
import domain.recipe.*
import cats.effect.Sync
import cats.syntax.all.given
import org.aulune.commons.errors.*
import org.typelevel.log4cats.LoggerFactory
import java.util.UUID


final class RecipeServiceImpl[F[_]: Sync: LoggerFactory](
    repo: RecipeRepository[F],
    verifier: AccessTokenVerifier[F],
) extends RecipeService[F]:
  private val logger = LoggerFactory[F].getLogger
  private def error(
      reason: RecipeServiceError,
      message: String,
      status: ErrorStatus = ErrorStatus.InvalidArgument,
  ) = ErrorResponse(
    status,
    message,
    ErrorDetails(info = Some(ErrorInfo(reason, Domain))),
  )

  private val missing = error(
    RecipeNotFound,
    "Recipe not found or unavailable for this action.",
    ErrorStatus.NotFound,
  )
  private val invalid = error(
    InvalidRecipe,
    "Check recipe fields, nutrition, difficulty, category and allergens.",
  )

  private def authenticated[A](
      token: String,
  )(run: UUID => Result[A]): Result[A] = verifier
    .decode(token)
    .flatMap {
      case Some(user) => run(user)
      case None       => reject[A](Unauthenticated)
    }
    .handleErrorWith(e =>
      logger.error(e)("Recipe request failed") *> reject[A](Internal),
    )

  private def reject[A](e: ErrorResponse): Result[A] = Sync[F].pure(Left(e))

  private def resource(r: Recipe): RecipeResource =
    val c = r.content
    RecipeResource(
      r.id,
      r.authorId,
      c.title,
      c.ingredients,
      c.steps,
      c.cookingMinutes,
      c.imageUrl,
      c.calories,
      c.difficulty,
      c.category,
      c.allergens,
    )

  private def normalize(value: String): String =
    value.strip.toLowerCase(java.util.Locale.ROOT)

  private def content(r: WriteRecipeRequest) = RecipeContent(
    r.title.trim,
    r.ingredients.map(_.trim),
    r.steps.map(_.trim),
    r.cookingMinutes,
    r.imageUrl.map(_.trim),
    r.calories,
    r.difficulty.map(normalize),
    r.category.map(normalize),
    r.allergens.map(_.map(normalize).distinct),
  )

  def create(
      request: WriteRecipeRequest,
      token: String,
  ): Result[RecipeResource] = authenticated(token) { user =>
    val c = content(request)
    if request.allergens.exists(_.size > 32) || !c.valid then reject(invalid)
    else
      Sync[F]
        .delay(Recipe(UUID.randomUUID(), user, c))
        .flatMap(r => repo.create(r).as(Right(resource(r))))
  }

  def get(id: UUID, token: String): Result[RecipeResource] = authenticated(
    token,
  )(_ => repo.get(id).map(_.map(resource).toRight(missing)))

  def update(
      id: UUID,
      request: WriteRecipeRequest,
      token: String,
  ): Result[RecipeResource] = authenticated(token) { user =>
    val r = Recipe(id, user, content(request))
    if request.allergens.exists(_.size > 32) || !r.content.valid then reject(invalid)
    else repo.update(r).map(ok => Either.cond(ok, resource(r), missing))
  }

  def delete(id: UUID, token: String): Result[Unit] = authenticated(token)(
    user => repo.delete(id, user).map(ok => Either.cond(ok, (), missing)),
  )

  private def page(
      collection: Collection,
      filters: RecipeFilters,
      limit: Int,
      offset: Int,
      token: String,
  ): Result[RecipePage] = authenticated(token) { user =>
    val filter = RecipeFilter(
      filters.ingredient.map(normalize).distinct,
      filters.maxMinutes,
      filters.minCalories,
      filters.maxCalories,
      filters.difficulty.map(normalize),
      filters.category.map(normalize),
      filters.excludeAllergen.map(normalize).distinct,
    )
    if !filter.valid then
      reject(error(InvalidFilter, "Invalid filter value or calorie range."))
    else if limit < 1 || limit > 50 || offset < 0 then
      reject(error(InvalidPage, "Expected limit 1–50 and nonnegative offset."))
    else
      repo
        .list(user, collection, filter, limit + 1, offset)
        .map(rows =>
          Right(RecipePage(rows.take(limit).map(resource), rows.size > limit)),
        )
  }

  def feed(filters: RecipeFilters, limit: Int, token: String): Result[RecipePage] =
    page(Collection.Feed, filters, limit, 0, token)
  def mine(filters: RecipeFilters, limit: Int, offset: Int, token: String): Result[RecipePage] =
    page(Collection.Mine, filters, limit, offset, token)
  def favorites(filters: RecipeFilters, limit: Int, offset: Int, token: String): Result[RecipePage] =
    page(Collection.Favorites, filters, limit, offset, token)

  def swipe(id: UUID, request: SwipeRequest, token: String): Result[Unit] =
    authenticated(token) { user =>
      val decision = request.direction match
        case "right" => Some(Swipe.Like)
        case "left"  => Some(Swipe.Skip)
        case _       => None
      decision match
        case None => reject(error(InvalidSwipe, "Expected left or right."))
        case Some(value) =>
          repo.swipe(id, user, value).map(ok => Either.cond(ok, (), missing))
    }

  def undo(id: UUID, token: String): Result[Unit] =
    authenticated(token)(user => repo.undo(id, user).as(Right(())))
