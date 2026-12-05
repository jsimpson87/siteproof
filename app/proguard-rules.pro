# Siteproof release shrinking rules.
# Room, Compose and AndroidX ship their own consumer rules; add app-specific
# keep rules here only when a release-build test proves they are needed.

# Keep line numbers so release crash stack traces can be decoded with mapping.txt.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
