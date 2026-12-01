plugins {
	java
}

dependencies {
	testImplementation(libs.spring.web)
	testImplementation(testFixtures(project(":hotel-service")))
}

tasks.test {
	systemProperty("hbs.hotel.test-key-directory", rootProject.file("config/hotel").absolutePath)
}
