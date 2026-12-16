package org.aulune.recepto
package api
package recipe


import application.recipe.*
import io.circe.generic.extras.Configuration
import io.circe.generic.extras.semiauto.deriveConfiguredEncoder
import io.circe.generic.extras.semiauto.deriveConfiguredDecoder
import io.circe.Encoder
import io.circe.Decoder


private[recipe] object CirceCodecs:
  private given Configuration = baseConfig
  given Encoder[WriteRecipeRequest] = deriveConfiguredEncoder
  given Decoder[WriteRecipeRequest] = deriveConfiguredDecoder
  given Encoder[SwipeRequest] = deriveConfiguredEncoder
  given Decoder[SwipeRequest] = deriveConfiguredDecoder
  given Encoder[RecipeResource] = deriveConfiguredEncoder
  given Decoder[RecipeResource] = deriveConfiguredDecoder
  given Encoder[RecipePage] = deriveConfiguredEncoder
  given Decoder[RecipePage] = deriveConfiguredDecoder
