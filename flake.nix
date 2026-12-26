{
  description = "Chucken: Cantonese flashcards for Mandarin speakers";

  inputs.nixpkgs.url = "https://channels.nixos.org/nixos-unstable/nixexprs.tar.xz";

  outputs =
    { nixpkgs, ... }:
    let
      # Google ships Android build tools for these hosts only.
      systems = [
        "x86_64-linux"
        "x86_64-darwin"
        "aarch64-darwin"
      ];
      forEachSystem =
        f:
        nixpkgs.lib.genAttrs systems (
          system:
          f (
            import nixpkgs {
              inherit system;
              config = {
                allowUnfree = true;
                android_sdk.accept_license = true;
              };
            }
          )
        );
    in
    {
      devShells = forEachSystem (
        pkgs:
        let
          # Keep in step with compileSdk and buildToolsVersion in app/build.gradle.kts.
          platform = "37.2";
          buildTools = "37.0.0";
          sdk =
            (pkgs.androidenv.composeAndroidPackages {
              platformVersions = [ platform ];
              buildToolsVersions = [ buildTools ];
              includeEmulator = false;
              includeNDK = false;
              includeCmake = false;
              includeSources = false;
              includeSystemImages = false;
            }).androidsdk;
          sdkRoot = "${sdk}/libexec/android-sdk";
          jdk = pkgs.jdk21;
          python = pkgs.python3;
        in
        {
          default = pkgs.mkShellNoCC {
            packages = [
              sdk
              jdk
              python
              pkgs.nodejs # For the web app.
              pkgs.lean4 # Its model of syncing judges the tests of it.
              (pkgs.gradle_9.override { java = jdk; })
            ]
            ++ pkgs.lib.optional pkgs.stdenv.hostPlatform.isDarwin pkgs.xcodegen;
            JAVA_HOME = jdk.home;
            ANDROID_HOME = sdkRoot;
            # The aapt2 that Gradle downloads does not run on NixOS; use the SDK's.
            ORG_GRADLE_PROJECT_android_aapt2FromMavenOverride = "${sdkRoot}/build-tools/${buildTools}/aapt2";
          };
        }
      );

      formatter = forEachSystem (pkgs: pkgs.nixfmt);
    };
}
