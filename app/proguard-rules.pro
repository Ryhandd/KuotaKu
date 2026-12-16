# KuotaKu has no reflection-based libraries. Keep rules are only for
# components declared in the manifest (handled automatically by AAPT).
-repackageclasses ''
-allowaccessmodification
-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
    public static void check*(...);
    public static void throw*(...);
}
