group = "ru.mephi"

subprojects {
	group = rootProject.group

	plugins.withType<JavaPlugin> {
		repositories {
			mavenCentral()
		}

		extensions.configure<JavaPluginExtension> {
			toolchain {
				languageVersion = JavaLanguageVersion.of(libs.versions.java.get().toInt())
			}
		}

		dependencies {
			add("testImplementation", platform(libs.spring.boot.dependencies))
			add("testImplementation", libs.spring.boot.starter.test)
			add("testRuntimeOnly", libs.junit.platform.launcher)
		}

		tasks.withType<Test>().configureEach {
			useJUnitPlatform()
			outputs.upToDateWhen { false }
			outputs.doNotCacheIf("Проверки обращаются к работающему стенду") { true }
		}
	}
}
