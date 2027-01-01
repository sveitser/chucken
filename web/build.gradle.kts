plugins {
    alias(libs.plugins.kotlin.multiplatform)
}

kotlin {
    js {
        useEsModules()
        browser { commonWebpackConfig { outputFileName = "chucken.js" } }
        binaries.executable()
    }
    sourceSets {
        jsMain.dependencies {
            implementation(project(":shared"))
            implementation(libs.coroutines)
            implementation(npm("qrcode-generator", "2.0.4"))
        }
    }
}

// The same files as the apps have. As .txt they are sent compressed by GitHub Pages.
tasks.named<ProcessResources>("jsProcessResources") {
    from("../app/src/main/assets") {
        include("deck.tsv", "sources.tsv", "voices.tsv", "words.tsv", "frequency.tsv", "dictionary.tsv")
        rename("tsv$", "txt")
    }
    from("../app/src/main/res/font/lxgw_wenkai_tc_bold.ttf")
    from("../ios/Canto/Assets.xcassets/AppIcon.appiconset/icon.png")
}
