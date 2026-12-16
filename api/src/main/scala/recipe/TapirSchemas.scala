package org.aulune.recepto
package api
package recipe


import application.recipe.*
import sttp.tapir.Schema
import sttp.tapir.Validator
import sttp.tapir.generic.Configuration


private[recipe] object TapirSchemas:
  private given Configuration = tapirConfig
  given Schema[WriteRecipeRequest] = Schema.derived[WriteRecipeRequest]
  given Schema[SwipeRequest] = Schema
    .derived[SwipeRequest]
    .modify(_.direction)(
      _.validate(Validator.enumeration(List("left", "right"))),
    )
  given Schema[RecipeResource] = Schema.derived[RecipeResource]
  given Schema[RecipePage] = Schema.derived[RecipePage]
