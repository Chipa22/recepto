package org.aulune.recepto
package domain
package recipe

import java.util.UUID

final case class Recipe(id: UUID, authorId: UUID, content: RecipeContent)


final case class RecipeContent(
    title: String,
    ingredients: List[String],
    steps: List[String],
    cookingMinutes: Int,
    imageUrl: Option[String],
):
  def valid: Boolean =
    def validText(s: String, max: Int) =
      s.nonEmpty && s.length <= max && !s.contains('\u0000') && !s.isBlank
    def validList(xs: List[String], max: Int) =
      xs.nonEmpty && xs.size <= 100 && xs.forall(validText(_, max))
    validText(title, 150) && validList(ingredients, 250) && validList(
      steps,
      2000,
    ) &&
    cookingMinutes >= 1 && cookingMinutes <= 1440 && imageUrl.forall { url =>
      url.length <= 2048 && scala.util
        .Try(new java.net.URI(url))
        .toOption
        .exists(u =>
          u.getScheme == "https" && u.getHost != null && u.getUserInfo == null,
        )
    }


enum Swipe:
  case Like, Skip


enum Collection:
  case Feed, Favorites, Mine
