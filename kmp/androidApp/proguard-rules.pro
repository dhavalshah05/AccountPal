# Room creates WorkManager's database by reflection during app startup.
-keep class androidx.work.impl.WorkDatabase_Impl {
    public <init>();
}
