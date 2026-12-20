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
    calories: Option[Int] = None,
    difficulty: Option[String] = None,
    category: Option[String] = None,
    allergens: Option[List[String]] = None,
):
  def valid: Boolean =
    def validText(s: String, max: Int) =
      s.nonEmpty && s.codePointCount(0, s.length) <= max && !s.contains('\u0000') && !s.isBlank
    def validList(xs: List[String], max: Int) =
      xs.nonEmpty && xs.size <= 100 && xs.forall(validText(_, max))
    validText(title, 150) && validList(ingredients, 250) && validList(
      steps,
      2000,
    ) &&
    calories.forall(RecipeFilter.validCalories) &&
    difficulty.forall(RecipeFilter.difficulties.contains) &&
    category.forall(RecipeFilter.validLabel) &&
    allergens.forall(RecipeFilter.validLabels) &&
    cookingMinutes >= 1 && cookingMinutes <= 1440 && imageUrl.forall { url =>
      url.codePointCount(0, url.length) <= 2048 && scala.util
        .Try(new java.net.URI(url))
        .toOption
        .exists(u =>
          "https".equalsIgnoreCase(u.getScheme) && u.getHost != null &&
            u.getUserInfo == null && !u.getRawAuthority.endsWith(":") &&
            (u.getPort == -1 || (u.getPort >= 1 && u.getPort <= 65535)),
        )
    }


enum Swipe:
  case Like, Skip


enum Collection:
  case Feed, Favorites, Mine


object RecipeFilter:
  val difficulties = Set("easy", "medium", "hard")

  def validCalories(kcal: Int): Boolean = kcal >= 0 && kcal <= 100000

  def validLabel(s: String): Boolean =
    !s.isBlank && s.codePointCount(0, s.length) <= 64 && !s.contains('\u0000')

  def validLabels(xs: List[String]): Boolean =
    xs.size <= 32 && xs.forall(validLabel)


final case class RecipeFilter(
    ingredients: List[String],
    maxMinutes: Option[Int],
    minCalories: Option[Int],
    maxCalories: Option[Int],
    difficulty: Option[String],
    category: Option[String],
    excluded: List[String],
):
  import RecipeFilter.*

  def valid: Boolean =
    validLabels(ingredients) && validLabels(excluded) &&
    maxMinutes.forall(n => n >= 1 && n <= 1440) &&
    minCalories.forall(validCalories) && maxCalories.forall(validCalories) &&
    minCalories.forall(lo => maxCalories.forall(hi => lo <= hi)) &&
    difficulty.forall(difficulties.contains) && category.forall(validLabel)
