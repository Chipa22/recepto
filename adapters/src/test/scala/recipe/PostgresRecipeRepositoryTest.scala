package org.aulune.recepto
package adapters
package recipe


import cats.effect.IO
import cats.effect.unsafe.implicits.global
import doobie.Transactor
import domain.recipe.*
import org.aulune.commons.testing.PostgresTestContainer
import org.scalatest.funsuite.AnyFunSuite
import java.util.UUID


final class PostgresRecipeRepositoryTest
    extends AnyFunSuite
    with PostgresTestContainer:
  test("isolate users, replace and undo swipes, cascade deletions") {
    withTransactor { xa =>
      val repo = new PostgresRecipeRepository[IO](xa)
      val author = UUID.randomUUID()
      val viewer = UUID.randomUUID()
      val other = UUID.randomUUID()
      val id = UUID.randomUUID()
      val recipe = Recipe(
        id,
        author,
        RecipeContent("Rice", List("Rice", "Water"), List("Boil"), 15, None),
      )
      def feed = repo.list(viewer, Collection.Feed, 20, 0)
      def likes(user: UUID) = repo.list(user, Collection.Favorites, 20, 0)
      for
        _ <- repo.create(recipe)
        initial <- feed
        own <- repo.list(author, Collection.Feed, 20, 0)
        edited <- repo.update(recipe.copy(authorId = viewer))
        deleted <- repo.delete(id, viewer)
        self <- repo.swipe(id, author, Swipe.Like)
        _ <- repo.swipe(id, viewer, Swipe.Like)
        _ <- repo.swipe(id, viewer, Swipe.Like)
        liked <- likes(viewer)
        hidden <- feed
        unrelated <- likes(other)
        _ <- repo.swipe(id, viewer, Swipe.Skip)
        skipped <- likes(viewer)
        afterSkip <- feed
        _ <- repo.undo(id, viewer)
        restored <- feed
        _ <- repo.swipe(id, viewer, Swipe.Like)
        removed <- repo.delete(id, author)
        afterDelete <- likes(viewer)
      yield
        val _ = assert(initial == List(recipe) && own.isEmpty)
        val _ = assert(!edited && !deleted && !self)
        val _ =
          assert(liked == List(recipe) && unrelated.isEmpty && hidden.isEmpty)
        val _ = assert(skipped.isEmpty && afterSkip.isEmpty)
        val _ = assert(restored == initial)
        assert(removed && afterDelete.isEmpty)
    }.unsafeRunSync()
  }
