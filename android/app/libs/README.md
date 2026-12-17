# app/libs — 外部 SDK（.aar）の置き場所

| ファイル名（この名前で置く） | 中身 | 包んでいるクラス |
|---|---|---|
| `camera-sdk.aar` | カメラ用 SDK | `camera/CameraSdkAdapter`・`camera/CameraSdkMapper` |
| `device-sdk.aar` | 付属機器用 SDK | `device/DeviceSdkAdapter`・`device/DeviceSdkMapper` |

- 置いてあれば、その .aar を使ってビルドします。
- 置いていなければ、`app/src/stub/camera/java`・`app/src/stub/device/java` の **空実装** を使ってビルドします（SDK が届く前でもビルドと画面の確認ができる）。
- 切り替えは `app/build.gradle` の先頭（`sdkAars`）で、ファイルがあるかどうかだけで決まります。
- メーカーの .aar のファイル名が違うときは、上の名前に変えて置くか、`app/build.gradle` の `sdkAars` を書き換えます。
- .aar はコミットしてよい設定にしてあります（`android/.gitignore` の `!app/libs/*.aar`）。人によって「あり／なし」が違うと、ビルドの中身が変わるためです。
