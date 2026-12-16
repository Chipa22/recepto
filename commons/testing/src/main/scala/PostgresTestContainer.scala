package org.aulune.commons
package testing


import cats.effect.IO
import cats.effect.unsafe.implicits.global
import cats.syntax.all.given
import com.dimafeng.testcontainers.PostgreSQLContainer
import cats.effect.Resource
import com.zaxxer.hikari.HikariConfig
import doobie.hikari.HikariTransactor
import doobie.util.transactor.Transactor
import org.aulune.recepto.migrations.Migrations
import org.testcontainers.utility.DockerImageName


/** Use a disposable local cluster when requested, otherwise start a fresh
 *  container.
 */
trait PostgresTestContainer:
  private val changelogPath = "db/changelog/db.changelog-master.xml"

  protected def withTransactor[A](action: Transactor[IO] => IO[A]): IO[A] =
    sys.env.get("RECEPTO_TEST_PG_PORT") match
      case Some(port) =>
        val url = s"jdbc:postgresql://127.0.0.1:${port.toInt}/postgres"
        runMigrated(
          url,
          "postgres",
          sys.env("RECEPTO_TEST_PG_PASSWORD"),
          action,
        )
      case None =>
        val container = Resource.make(IO.blocking {
          val db = PostgreSQLContainer
            .Def(dockerImageName = DockerImageName.parse("postgres:17-alpine"))
            .start()
          db
        })(db => IO.blocking(db.stop()))
        container.use(db =>
          runMigrated(db.jdbcUrl, db.username, db.password, action),
        )

  private def runMigrated[A](
      url: String,
      user: String,
      password: String,
      action: Transactor[IO] => IO[A],
  ): IO[A] =
    val config = new HikariConfig()
    config.setDriverClassName("org.postgresql.Driver")
    config.setJdbcUrl(url)
    config.setUsername(user)
    config.setPassword(password)
    config.setMaximumPoolSize(1)
    val transactor = HikariTransactor.fromHikariConfig[IO](config, None)

    for
      _ <- Migrations.run[IO](
        url,
        user,
        password,
        changelogPath,
      )
      result <- transactor.use(action)
    yield result
