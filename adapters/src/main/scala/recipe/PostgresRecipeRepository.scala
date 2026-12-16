package org.aulune.recepto
package adapters
package recipe


import domain.recipe.*
import cats.effect.MonadCancelThrow
import cats.syntax.all.given
import doobie.*
import doobie.implicits.*
import doobie.postgres.implicits.*
import java.util.UUID


final class PostgresRecipeRepository[F[_]: MonadCancelThrow](xa: Transactor[F])
    extends RecipeRepository[F]:
  private val select =
    fr"""SELECT r.id,r.author_id,r.title,r.ingredients,r.steps,r.cooking_minutes,r.image_url,
      r.calories,r.difficulty,r.category,r.allergens
                            FROM recipes r"""

  def create(recipe: Recipe): F[Unit] =
    val c = recipe.content
    sql"""INSERT INTO recipes(id,author_id,title,ingredients,steps,cooking_minutes,image_url,
          calories,difficulty,category,allergens)
          VALUES (${recipe.id},${recipe.authorId},${c.title},${c.ingredients},${c.steps},${c.cookingMinutes},${c.imageUrl},
          ${c.calories},${c.difficulty},${c.category},${c.allergens})""".update.run
      .transact(xa)
      .void

  def get(id: UUID): F[Option[Recipe]] =
    (select ++ fr"WHERE r.id=$id").query[Recipe].option.transact(xa)

  def update(recipe: Recipe): F[Boolean] =
    val c = recipe.content
    sql"""UPDATE recipes SET title=${c.title}, ingredients=${c.ingredients}, steps=${c.steps},
          cooking_minutes=${c.cookingMinutes}, image_url=${c.imageUrl},
          calories=${c.calories}, difficulty=${c.difficulty}, category=${c.category}, allergens=${c.allergens}
          WHERE id=${recipe.id} AND author_id=${recipe.authorId}""".update.run
      .transact(xa)
      .map(_ == 1)

  def delete(id: UUID, user: UUID): F[Boolean] =
    sql"DELETE FROM recipes WHERE id=$id AND author_id=$user".update.run
      .transact(xa)
      .map(_ == 1)

  def list(
      user: UUID,
      collection: Collection,
      filters: RecipeFilter,
      limit: Int,
      offset: Int,
  ): F[List[Recipe]] =
    val scope = collection match
      case Collection.Feed => fr"""WHERE r.author_id <> $user AND NOT EXISTS
        (SELECT 1 FROM swipes s WHERE s.recipe_id=r.id AND s.user_id=$user)"""
      case Collection.Mine => fr"WHERE r.author_id=$user"
      case Collection.Favorites => fr"""JOIN swipes s ON s.recipe_id=r.id
        WHERE s.user_id=$user AND s.liked"""
    val order = collection match
      case Collection.Favorites => fr"ORDER BY s.updated_at DESC,s.recipe_id DESC"
      case _ => fr"ORDER BY r.created_at DESC,r.id DESC"
    (select ++ scope ++ conditions(filters) ++ order ++ fr"LIMIT $limit OFFSET $offset")
      .query[Recipe]
      .to[List]
      .transact(xa)

  private def conditions(f: RecipeFilter): Fragment =
    val bounds = List(
      f.maxMinutes.map(n => fr"AND r.cooking_minutes <= $n"),
      f.minCalories.map(n => fr"AND r.calories >= $n"),
      f.maxCalories.map(n => fr"AND r.calories <= $n"),
      f.difficulty.map(d => fr"AND r.difficulty = $d"),
      f.category.map(c => fr"AND r.category = $c"),
    ).flatten
    // A missing allergen declaration is distinct from an explicit empty list.
    val exclusions = Option.when(f.excluded.nonEmpty)(
      fr"AND r.allergens IS NOT NULL AND NOT (r.allergens && ${f.excluded}::text[])",
    )
    val products = f.ingredients.map { term =>
      fr"""AND EXISTS (
        SELECT 1 FROM unnest(r.ingredients) AS item(name)
        WHERE strpos(lower(item.name COLLATE "und-x-icu"), $term) > 0
      )"""
    }
    (bounds ++ exclusions ++ products).foldLeft(Fragment.empty)(_ ++ _)

  def swipe(id: UUID, user: UUID, decision: Swipe): F[Boolean] =
    val liked = decision == Swipe.Like
    sql"""INSERT INTO swipes(user_id,recipe_id,liked)
          SELECT $user,id,$liked FROM recipes WHERE id=$id AND author_id <> $user FOR KEY SHARE
          ON CONFLICT(user_id,recipe_id) DO UPDATE SET liked=EXCLUDED.liked,
          updated_at=CASE WHEN swipes.liked=EXCLUDED.liked THEN swipes.updated_at ELSE now() END""".update.run
      .transact(xa)
      .map(_ == 1)

  def undo(id: UUID, user: UUID): F[Unit] =
    sql"DELETE FROM swipes WHERE recipe_id=$id AND user_id=$user".update.run
      .transact(xa)
      .void
