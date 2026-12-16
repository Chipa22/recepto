package org.aulune.recepto
package application
package recipe


import org.aulune.commons.errors.ErrorResponse
import org.aulune.commons.errors.ErrorReason
import java.util.UUID


final case class WriteRecipeRequest(
    title: String,
    ingredients: List[String],
    steps: List[String],
    cookingMinutes: Int,
    imageUrl: Option[String],
)


final case class RecipeResource(
    id: UUID,
    authorId: UUID,
    title: String,
    ingredients: List[String],
    steps: List[String],
    cookingMinutes: Int,
    imageUrl: Option[String],
)


final case class SwipeRequest(direction: String)
final case class RecipePage(recipes: List[RecipeResource], hasMore: Boolean)


enum RecipeServiceError(val reason: String) extends ErrorReason(reason):
  case InvalidRecipe extends RecipeServiceError("INVALID_RECIPE")
  case InvalidSwipe extends RecipeServiceError("INVALID_SWIPE")
  case InvalidPage extends RecipeServiceError("INVALID_PAGE")
  case RecipeNotFound extends RecipeServiceError("RECIPE_NOT_FOUND")


trait RecipeService[F[_]]:
  type Result[A] = F[Either[ErrorResponse, A]]
  def create(request: WriteRecipeRequest, token: String): Result[RecipeResource]
  def get(id: UUID, token: String): Result[RecipeResource]
  def update(
      id: UUID,
      request: WriteRecipeRequest,
      token: String,
  ): Result[RecipeResource]
  def delete(id: UUID, token: String): Result[Unit]
  def feed(limit: Int, token: String): Result[RecipePage]
  def favorites(limit: Int, offset: Int, token: String): Result[RecipePage]
  def mine(limit: Int, offset: Int, token: String): Result[RecipePage]
  def swipe(id: UUID, request: SwipeRequest, token: String): Result[Unit]
  def undo(id: UUID, token: String): Result[Unit]
