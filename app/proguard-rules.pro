# Keep classes in their own packages. Repackaging moved a class that extends a
# package-private kotlin.text class into another package, so the release build
# crashed at startup with IllegalAccessError.
-keeppackagenames **
