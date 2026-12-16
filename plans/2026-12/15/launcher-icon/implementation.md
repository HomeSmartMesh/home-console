Status: Closed

# Launcher icon implementation

Concept 01 is the Home Console adaptive launcher icon. The transparent foreground was prepared with the built-in image generator from the selected sheet. The edit retained the teal cutaway house, amber pendant and cream radiator and extracted them onto a transparent canvas for the Android foreground. The app supplies a deep teal background and an 18 percent foreground inset. The [full concept sheet](launcher-concepts.png) retains the other nine options.

The signed local 0.8.3 (16) APK resolves the launcher resource to the adaptive icon and includes the foreground and background. The foreground alpha check measured a 32.2 dp radius after applying the inset, within the 33 dp test circle. APK SHA-256 is `e0e0c32417f8bb26fc4f8ebfb81996909a839fd30f9f1d73cadc2ae9197783ec`. The signing certificate matches the currently recorded local phone build. The preview APK is in the Electro Context cache under `projects/home-automation/.cache/launcher-icon/`.

The standard release build stopped on existing Android lint findings involving Activity Result dependencies and the local network security configuration. The local preview build used `-x :app:lintVitalRelease`. Physical launcher verification is pending.
