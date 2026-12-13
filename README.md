
<div align="center">
    <img width="162" height="162" alt="ic_launcher_foreground" src="https://github.com/user-attachments/assets/78e3a82f-8c15-4070-a9b9-4e6a7badec35" />
    <h1>Shell Script Manager</h1>
</div>


https://github.com/user-attachments/assets/e2a7bcef-918a-47fb-b973-ebfc413cc2b0

This is a rewrite of the previous project from [egui](https://github.com/machingclee/2025-10-15-shell-script-manager) into `tauri`



## Installation

Apple Silicon, macOS 26 or newer:

```bash
brew install --cask machingclee/tap/shell-script-manager
xattr -cr "/Applications/shell-script-manager.app"
```

The build is ad hoc signed and not notarized, so Gatekeeper blocks the first launch until the quarantine attribute is cleared. After that, launch the app normally.

## App Layout

This application aims at managing documentation (markdowns) and shell scripts. A project management app for programmer.

<img width="1870" height="1103" alt="image" src="https://github.com/user-attachments/assets/46ac5ac0-3787-47a7-bd37-47c8c59781ed" />






## Sidecared Backend

On each launch, it will randomly pick an available port to launch our graalvm-compiled spring boot backend. 

This desktop application has two backends:

- the Rust-native backend by Tauri for OS-level API, and
- the GraalVM complied backend of Spring Boot for App Level API

  <img width="1412" height="912" alt="image" src="https://github.com/user-attachments/assets/7a7838f5-6de9-45b7-91e7-c0b54c045a33" />


## Schema of the Application

<img width="2600" height="2340" alt="image" src="https://github.com/user-attachments/assets/e307e181-deae-4332-b62d-7dad670c4ce4" />




