package org.aulune.recepto
package domain
package recipe

import org.scalatest.funsuite.AnyFunSuite


final class RecipeTest extends AnyFunSuite:
  private val oats =
    RecipeContent("Oats", List("50 g oats"), List("Boil"), 10, None)

  test("require nonblank ingredients, steps and title") {
    val _ = assert(oats.valid)
    val _ = assert(!oats.copy(title = " ").valid)
    val _ = assert(!oats.copy(ingredients = Nil).valid)
    assert(!oats.copy(steps = List(" ")).valid)
  }
  test("bound cooking time and list sizes") {
    val _ = assert(!oats.copy(cookingMinutes = 0).valid)
    val _ = assert(oats.copy(cookingMinutes = 1440).valid)
    val _ = assert(!oats.copy(cookingMinutes = 1441).valid)
    assert(!oats.copy(ingredients = List.fill(101)("salt")).valid)
  }
  test("only accept HTTPS image URLs without credentials") {
    val _ =
      assert(oats.copy(imageUrl = Some("https://example.org/oats.jpg")).valid)
    val _ = assert(!oats.copy(imageUrl = Some("file:///oats.jpg")).valid)
    assert(!oats.copy(imageUrl = Some("https://user@example.org/a")).valid)
  }
