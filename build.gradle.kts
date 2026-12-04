plugins {
// Uncomment if you are using IntelliJ.
//  idea
    java
    id("com.azuredoom.hytale-tools") version "1.+"
}


tasks.withType<Javadoc>().configureEach {
    (options as org.gradle.external.javadoc.StandardJavadocDocletOptions).addStringOption("Xdoclint:-missing", "-quiet")
}

group = project.property("group").toString()

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(property("java_version").toString().toInt()))
}

hytaleTools {
    javaVersion = property("java_version").toString().toInt()
    hytaleVersion = property("hytale_version").toString()
    manifestServerVersion = property("manifestServerVersion").toString()
    manifestGroup = property("manifest_group").toString()
    modId = property("mod_id").toString()
    modDescription = property("mod_description").toString()
    modUrl = property("mod_url").toString()
    mainClass = property("main_class").toString()
    modCredits = property("mod_author").toString()
    manifestDependencies = property("manifest_dependencies").toString()
    manifestOptionalDependencies = property("manifest_opt_dependencies").toString()
    curseforgeId = property("curseforgeID").toString()
    disabledByDefault = property("disabled_by_default").toString().toBoolean()
    includesPack = property("includes_pack").toString().toBoolean()
    patchline = property("patchline").toString()
    injectServerJavadocsIntoSources = property("injectServerJavadocsIntoSources").toString().toBoolean()
    generateAssetsBinary = property("generateAssetsBinary").toString().toBoolean()
    // hytaleHomeOverride = property("hytaleHomeOverride").toString()
}

repositories {
    mavenCentral()
}

// Uncomment if you are using IntelliJ.
// idea {
//     module {
//         isDownloadSources = true
//         isDownloadJavadoc = true
//     }
// }

tasks.named<Jar>("jar") {
    archiveBaseName.set(project.property("mod_name").toString())
    archiveVersion.set(project.property("version").toString())
}

// Generate the model and UI-only preview assets from the actual uploaded textures.
// The 600 combinations stay out of Java and no generated JSON is checked in.
val pogoColorTextures = layout.projectDirectory.dir("src/main/resources/Common/Items/PogoJump/Basic Colours")
val pogoModelTemplate = layout.projectDirectory.file("src/main/resources/Server/Models/PogoJump/PogoStick.json")
val pogoPreviewTemplate = layout.projectDirectory.file("src/main/resources/Server/Item/Items/PogoJump/PogoJump_Preview_gingerbread.json")
val generatedPogoColors = layout.buildDirectory.dir("generated/pogoColorAssets")

val generatePogoColorAssets by tasks.registering {
    inputs.dir(pogoColorTextures)
    inputs.file(pogoModelTemplate)
    inputs.file(pogoPreviewTemplate)
    outputs.dir(generatedPogoColors)
    doLast {
        val root = generatedPogoColors.get().asFile
        root.deleteRecursively()
        val modelDir = root.resolve("Server/Models/PogoJump").apply { mkdirs() }
        val previewDir = root.resolve("Server/Item/Items/PogoJump").apply { mkdirs() }
        val modelTemplate = pogoModelTemplate.asFile.readText()
        val previewTemplate = pogoPreviewTemplate.asFile.readText()
        val bodies = listOf("Black", "Blue", "Brown", "Charcoal", "Cream", "Green", "Grey", "Lime", "Orange", "Pink", "Purple", "Red", "Turquoise", "White", "Yellow")
        val handles = listOf("Blue", "Green", "Grey", "Orange", "Pink", "Purple", "Red", "Yellow")
        val lights = listOf("Amber", "Blue", "Green", "Purple", "Red")
        for (body in bodies) for (handle in handles) for (light in lights) {
            val key = "${body}_${handle}_${light}"
            val file = "PogoStickTexture_${key}.png"
            check(pogoColorTextures.file(file).asFile.isFile) { "Missing pogo color texture: ${file}" }
            val texture = "Items/PogoJump/Basic Colours/${file}"
            modelDir.resolve("PogoJump_Skin_custom_${key}.json").writeText(
                modelTemplate.replace("Items/PogoJump/Textures/PogoStickTexture_CandyCane.png", texture))
            previewDir.resolve("PogoJump_Preview_custom_${key}.json").writeText(
                previewTemplate.replace("Items/PogoJump/Textures/PogoStickTexture_GingerBread.png", texture))
        }
    }
}

tasks.processResources {
    from(generatePogoColorAssets)
}
