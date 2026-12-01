plugins {
	java
}

dependencies {
	testImplementation(libs.spring.web)
	testImplementation(testFixtures(project(":hotel-service")))
}
