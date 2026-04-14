{
  perSystem =
    { config, kanjiheal, pkgs, ... }:
    let
      inherit (kanjiheal)
        androidComposition
        androidSdkRoot
        buildToolsVersion
        ;

      javaHome = "${pkgs.jdk21}/lib/openjdk";
      aapt2Override =
        "${androidSdkRoot}/build-tools/${buildToolsVersion}/aapt2";
    in
    {
      devShells.default = pkgs.mkShell {
        packages = with pkgs; [
          androidComposition.androidsdk
          androidenv.androidPkgs.platform-tools
          clojure
          clojure-lsp
          git
          gradle
          jdk21
          just
        ];

        env.ANDROID_HOME = androidSdkRoot;
        env.ANDROID_SDK_ROOT = androidSdkRoot;
        env.JAVA_HOME = javaHome;
        env.GRADLE_OPTS =
          "-Dorg.gradle.project.android.aapt2FromMavenOverride=${aapt2Override}";

        shellHook = ''
          export PATH="$ANDROID_SDK_ROOT/cmdline-tools/latest/bin:$ANDROID_SDK_ROOT/platform-tools:$PATH"
          echo "KanjiHeal dev shell"
          echo "  ANDROID_SDK_ROOT=$ANDROID_SDK_ROOT"
          echo "  JAVA_HOME=$JAVA_HOME"
          echo "  Android Studio wrapper: nix run .#android-studio-kanjiheal"
        '';
      };

      devShells.studio = pkgs.mkShell {
        inputsFrom = [ config.devShells.default ];
        packages = [
          config.packages.android-studio-kanjiheal
          config.packages.android-studio-full
        ];
      };
    };
}
