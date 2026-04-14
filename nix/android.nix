{ inputs, ... }:
{
  perSystem =
    { pkgs, system, ... }:
    let
      buildToolsVersion = "35.0.0";
      androidComposition = pkgs.androidenv.composeAndroidPackages {
        cmdLineToolsVersion = "16.0";
        toolsVersion = "26.1.1";
        platformVersions = [ "35" ];
        buildToolsVersions = [ buildToolsVersion ];
        includeEmulator = false;
        includeNDK = false;
        includeSources = false;
        includeSystemImages = false;
      };

      androidSdkRoot = "${androidComposition.androidsdk}/libexec/android-sdk";
    in
    {
      _module.args.kanjiheal = {
        inherit
          androidComposition
          androidSdkRoot
          buildToolsVersion
          ;
      };

      _module.args.pkgs = import inputs.nixpkgs {
        inherit system;
        config = {
          android_sdk.accept_license = true;
          allowUnfree = true;
        };
      };
    };
}
