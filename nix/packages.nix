{
  perSystem =
    { kanjiheal, pkgs, ... }:
    let
      inherit (kanjiheal) androidComposition androidSdkRoot;

      androidStudioKanjiHeal = pkgs.writeShellApplication {
        name = "android-studio-kanjiheal";
        runtimeInputs = [ pkgs.android-studio ];
        text = ''
          export ANDROID_HOME="${androidSdkRoot}"
          export ANDROID_SDK_ROOT="${androidSdkRoot}"
          exec android-studio "$@"
        '';
      };
    in
    {
      packages = {
        android-sdk = androidComposition.androidsdk;
        android-studio = pkgs.android-studio;
        android-studio-full = pkgs.android-studio-full;
        android-studio-kanjiheal = androidStudioKanjiHeal;
      };
    };
}
