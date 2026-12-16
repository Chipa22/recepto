package org.aulune.recepto
package adapters


import cats.effect.IO
import cats.effect.unsafe.implicits.global
import org.scalatest.funsuite.AnyFunSuite
import pdi.jwt.JwtCirce
import pdi.jwt.JwtAlgorithm
import pdi.jwt.JwtHeader
import pdi.jwt.JwtClaim
import java.security.KeyPairGenerator
import java.security.interfaces.ECPublicKey
import java.time.Instant
import java.util.UUID


final class JwtAccessTokenVerifierTest extends AnyFunSuite:
  private val generator = KeyPairGenerator.getInstance("EC")
  generator.initialize(256)
  private val keys = generator.generateKeyPair()
  private val verifier = new JwtAccessTokenVerifier[IO](
    "autentigo",
    "api",
    keys.getPublic.asInstanceOf[ECPublicKey],
  )
  private val user = UUID.randomUUID()
  private val now = Instant.now().getEpochSecond
  private def check(
      typ: String = "at+jwt",
      aud: String = "api",
      exp: Long = now + 600,
      iss: String = "autentigo",
  ) =
    val header = JwtHeader(JwtAlgorithm.ES256, typ)
    val claim = JwtClaim(
      issuer = Some(iss),
      subject = Some(user.toString),
      audience = Some(Set(aud)),
      issuedAt = Some(now),
      expiration = Some(exp),
    )
    val token = JwtCirce.encode(
      header.toJson,
      claim.toJson,
      keys.getPrivate,
      JwtAlgorithm.ES256,
    )
    verifier.decode(token).unsafeRunSync()

  test("accept autentigo access tokens") {
    assert(check().contains(user))
  }
  test("reject ID, refresh, expired and misdirected tokens") {
    val _ = assert(check("id_token+jwt").isEmpty)
    val _ = assert(check("autentigo-refresh+jwt").isEmpty)
    val _ = assert(check(exp = now - 1).isEmpty)
    val _ = assert(check(aud = "web").isEmpty)
    val _ = assert(check(iss = "other").isEmpty)
    assert(verifier.decode("bad").unsafeRunSync().isEmpty)
  }
