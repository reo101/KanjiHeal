inputs:
inputs.flake-parts.lib.mkFlake { inherit inputs; } {
  systems = import inputs.systems.outPath;

  imports = [
    inputs.flake-file.flakeModules.default
    ./nix
  ];

  flake-file = {
    nixConfig = {
      commit-lockfile-summary = "chore(flake): update `flake.lock`";
      extra-experimental-features = [
        "pipe-operators"
      ];
    };

    inputs = {
      systems.url = "github:nix-systems/default";
      nixpkgs.url = "github:nixos/nixpkgs/nixos-unstable";
      flake-file.url = "github:vic/flake-file";

      flake-parts = {
        url = "github:hercules-ci/flake-parts";
        inputs.nixpkgs-lib.follows = "nixpkgs";
      };
    };
  };

  debug = true;
}
