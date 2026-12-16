package org.aulune.recepto
package domain
package recipe

import java.util.UUID


trait RecipeRepository[F[_]]:
  def create(recipe: Recipe): F[Unit]
  def get(id: UUID): F[Option[Recipe]]
  def update(recipe: Recipe): F[Boolean]
  def delete(id: UUID, user: UUID): F[Boolean]
  def list(
      user: UUID,
      collection: Collection,
      filters: RecipeFilter,
      limit: Int,
      offset: Int,
  ): F[List[Recipe]]
  def swipe(id: UUID, user: UUID, decision: Swipe): F[Boolean]
  def undo(id: UUID, user: UUID): F[Unit]
