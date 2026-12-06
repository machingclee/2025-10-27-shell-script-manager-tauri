# Source of truth for the tap's copy of this cask.
#
# .github/workflows/release.yml copies this file into machingclee/homebrew-tap
# and rewrites the `version` and `sha256` lines for the tag being released. The
# url interpolates #{version}, so the asset name is the only other thing that
# has to stay in step with the workflow's ASSET_STEM.
cask "shell-script-manager" do
  version "2.4.1"
  sha256 "0000000000000000000000000000000000000000000000000000000000000000"

  url "https://github.com/machingclee/2025-10-27-shell-script-manager-tauri/releases/download/v#{version}/shell-script-manager_#{version}_aarch64.dmg"
  name "Shell Script Manager"
  desc "Manage markdown notes and shell scripts"
  homepage "https://github.com/machingclee/2025-10-27-shell-script-manager-tauri"

  # Apple Silicon only. The GraalVM sidecar is arm64 and its minimum OS is
  # macOS 26, so an Intel Mac or an older macOS has nothing it can run.
  depends_on arch: :arm64
  depends_on macos: ">= :tahoe"

  app "shell-script-manager.app"

  caveats <<~EOS
    This build is ad hoc signed and not notarized. It also needs macOS 26
    or newer, because the embedded backend was built with that minimum.

    Clear the quarantine attribute before the first launch:

      xattr -cr "/Applications/shell-script-manager.app"
  EOS
end
