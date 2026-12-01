import java.security.KeyPairGenerator
import java.util.Base64

plugins {
	java
	`java-test-fixtures`
}

dependencies {
	testFixturesImplementation(platform(libs.spring.boot.dependencies))
	testFixturesImplementation(libs.spring.boot.core)
	testFixturesImplementation(libs.spring.web)
	testFixturesImplementation(libs.spring.security.oauth2.jose)
	testImplementation(libs.spring.web)
}

val keyDirectory = rootProject.layout.projectDirectory.dir("config/hotel")
val publicKey = keyDirectory.file("jwt-public.pem").asFile
val privateKey = keyDirectory.file("jwt-private.pem").asFile

tasks.register("prepareHotelTestKeys") {
	description = ""
    outputs.files(publicKey, privateKey)

	doLast {
		val generator = KeyPairGenerator.getInstance("RSA")
		generator.initialize(2048)
		val keys = generator.generateKeyPair()
		val encoder = Base64.getMimeEncoder(64, "\n".toByteArray())

		keyDirectory.asFile.mkdirs()
		privateKey.writeText("-----BEGIN PRIVATE KEY-----\n${encoder.encodeToString(keys.private.encoded)}\n-----END PRIVATE KEY-----\n")
		publicKey.writeText("-----BEGIN PUBLIC KEY-----\n${encoder.encodeToString(keys.public.encoded)}\n-----END PUBLIC KEY-----\n")
	}
}

tasks.test {
	systemProperty("hbs.hotel.test-key-directory", keyDirectory.asFile.absolutePath)
}
