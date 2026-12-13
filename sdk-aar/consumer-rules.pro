# この aar を使うアプリで、SDK の公開クラスを難読化しない（メーカーの aar に入っていることが多い設定の例）。
-keep class com.example.mockscanner.sdk.** { public *; }
