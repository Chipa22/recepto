package org.aulune.recepto


import adapters.PemKey

import com.comcast.ip4s.Host
import com.comcast.ip4s.Port
import pureconfig.ConfigReader
import pureconfig.error.ExceptionThrown


final case class Config(
    app: Config.App,
    postgres: Config.Postgres,
    services: Config.Services,
) derives ConfigReader


object Config:
  final case class App(
      name: String,
      version: String,
      host: Host,
      port: Port,
  )

  final case class Postgres(uri: String, user: String, password: String)

  final case class Services(
      jwt: Services.Jwt,
  )

  object Services:
    /** Config for verifying autentigo-issued access tokens.
     *  @param issuer expected `iss` claim.
     *  @param publicKeyPem PEM-encoded EC public key autentigo signs access
     *    tokens with.
     */
    final case class Jwt(
        issuer: String,
        audience: String,
        publicKeyPem: PemKey,
    )

  given ConfigReader[Host] = ConfigReader.fromString { str =>
    Host.fromString(str) match
      case Some(h) => Right(h)
      case None    => Left(ExceptionThrown(new Exception("Incorrect host app")))
  }

  given ConfigReader[Port] = ConfigReader.fromString { str =>
    Port.fromString(str) match
      case Some(p) => Right(p)
      case None    => Left(ExceptionThrown(new Exception("Incorrect port app")))
  }

  given ConfigReader[PemKey] =
    ConfigReader.fromString(str => Right(PemKey(str)))
