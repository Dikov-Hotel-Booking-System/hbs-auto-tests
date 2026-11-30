import java.security.KeyPairGenerator
import java.util.Base64

plugins {
	java
}

dependencies {
	testImplementation(libs.spring.web)
	testImplementation(libs.spring.security.oauth2.jose)
}

val keyDirectory = rootProject.layout.projectDirectory.dir("config/hotel")
val publicKey = keyDirectory.file("jwt-public.pem").asFile
val privateKey = keyDirectory.file("jwt-private.pem").asFile

tasks.register("prepareHotelTestKeys") {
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
	outputs.upToDateWhen { false }
	outputs.doNotCacheIf("Проверки обращаются к работающему стенду") { true }
}
