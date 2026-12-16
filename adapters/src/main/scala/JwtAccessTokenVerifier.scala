package org.aulune.recepto
package adapters


import cats.effect.Sync
import cats.syntax.all.given
import com.nimbusds.jose.jwk.JWK
import pdi.jwt.JwtAlgorithm
import pdi.jwt.JwtCirce
import java.util.UUID
import java.security.interfaces.ECPublicKey
import scala.util.Try


trait AccessTokenVerifier[F[_]]:
  def decode(token: String): F[Option[UUID]]


final class JwtAccessTokenVerifier[F[_]: Sync](
    issuer: String,
    audience: String,
    key: ECPublicKey,
) extends AccessTokenVerifier[F]:
  def decode(token: String): F[Option[UUID]] = Sync[F].realTimeInstant.map {
    now =>
      for
        (header, claim, _) <-
          JwtCirce.decodeAll(token, key, Seq(JwtAlgorithm.ES256)).toOption
        if header.typ.contains("at+jwt") && claim.issuer.contains(issuer)
        if claim.audience.exists(_.contains(audience))
        if claim.issuedAt.exists(_ <= now.getEpochSecond) && claim.expiration
          .exists(_ > now.getEpochSecond)
        subject <- claim.subject
        user <- Try(UUID.fromString(subject)).toOption
        if user.toString == subject
      yield user
  }


object JwtAccessTokenVerifier:
  def build[F[_]: Sync](
      issuer: String,
      audience: String,
      pem: PemKey,
  ): F[JwtAccessTokenVerifier[F]] = Sync[F].delay {
    val key = JWK.parseFromPEMEncodedObjects(pem).toECKey
    require(
      !key.isPrivate && key.getCurve == com.nimbusds.jose.jwk.Curve.P_256,
      "Expected a public P-256 key",
    )
    new JwtAccessTokenVerifier[F](issuer, audience, key.toECPublicKey)
  }
