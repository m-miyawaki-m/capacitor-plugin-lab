# 02. シーケンス図集

## 概要

- ExternalReader の主な流れを、Mermaid のシーケンス図で示します。登場するのは、画面（store）→ JS の `ExternalReader` → Java の `ExternalReaderPlugin` → `CameraSdkAdapter` / `DeviceSdkAdapter` → SDK です。
- 図の SDK のメソッド名は、空実装（`android/app/src/stub/`）のものです。本物の SDK に差し替えたら、SDK の列だけが変わります。
- 載せている流れ: 1 起動と初期化 / 2 カメラで読み取る / 3 付属機器を探してつなぐ / 4 付属機器で読み取る / 5 SDK の切り替え / 6 電波切れ / 7 アプリが裏に回る・終わる / 8 失敗（権限がない・未接続）

登場する名前の略:

| 略 | 実体 |
|---|---|
| Store | `src/stores/reader.ts` |
| JS | `src/externalreader/`（`ExternalReader`） |
| Plugin | `externalreader/ExternalReaderPlugin.java` |
| Camera | `camera/CameraSdkAdapter.java`（変換は `CameraSdkMapper`） |
| Device | `device/DeviceSdkAdapter.java`（変換は `DeviceSdkMapper`） |
| CSDK / DSDK | カメラ用 SDK / 付属機器用 SDK（.aar、無ければ空実装） |

---

## 1. 起動と初期化

画面を開くと、store が **先にリスナーを登録してから** 2 つの SDK を順に初期化します（後から登録すると、最初のイベントを取りこぼすことがあるため）。片方が失敗しても、もう片方は使えます。

```mermaid
sequenceDiagram
  autonumber
  participant Store
  participant JS
  participant Plugin
  participant Camera
  participant Device
  participant CSDK
  participant DSDK

  Note over Plugin: アプリ起動時に load() が 1 回だけ呼ばれ、<br/>CameraSdkAdapter と DeviceSdkAdapter を作る
  Store->>JS: addListener(readResult / readError / readStateChange / connectionChange)
  Store->>JS: getSdkInfo()
  JS->>Plugin: getSdkInfo
  Plugin->>Camera: sdkVersion()
  Camera->>CSDK: getVersion()
  Plugin->>Device: sdkVersion()
  Device->>DSDK: getVersion()
  Plugin-->>Store: { camera, device }
  Store->>JS: initialize({ source: 'camera', licenseKey })
  JS->>Plugin: initialize
  Plugin->>Camera: initialize(key)
  Camera->>CSDK: init(key)
  Plugin-->>Store: resolve
  Store->>JS: initialize({ source: 'device', licenseKey })
  JS->>Plugin: initialize
  Plugin->>Device: initialize(key)
  Device->>DSDK: init(key)
  alt キーが不正
    DSDK-->>Device: DeviceSdkException(ERROR_LICENSE)
    Device-->>Plugin: ReaderException(E_LICENSE_INVALID)（DeviceSdkMapper で変換）
    Plugin-->>Store: reject { code: 'E_LICENSE_INVALID' }
  else 成功
    Plugin-->>Store: resolve
  end
```

## 2. カメラで読み取る

```mermaid
sequenceDiagram
  autonumber
  participant Store
  participant JS
  participant Plugin
  participant Camera
  participant CSDK

  Store->>JS: checkPermissions() / requestPermissions({ permissions: ['camera'] })
  JS-->>Store: { camera: 'granted' }
  Store->>JS: startRead({ source: 'camera' })
  JS->>Plugin: startRead
  Plugin->>Plugin: camera の権限を確認（最後の関門）
  Plugin->>Plugin: もう一方（Device）が読み取り中なら先に止める
  Plugin->>Camera: startRead()
  Camera->>CSDK: startScan(ScanCallback)
  Camera-->>Plugin: onReadStateChange(camera, reading)
  Plugin-->>Store: event readStateChange { camera, reading }
  Plugin-->>Store: resolve
  loop 読み取れるたび（SDK のスレッド）
    CSDK-->>Camera: onScanned(ScanData)
    Camera->>Camera: CameraSdkMapper.toReadResult()
    Camera-->>Plugin: onReadResult(ReadResult)
    Plugin-->>Store: event readResult { value, format, readAt, source }
  end
  opt 一時的に読み取れない
    CSDK-->>Camera: onScanError(ERROR_TIMEOUT)
    Camera-->>Plugin: onReadError(E_READ_FAILED)
    Plugin-->>Store: event readError（読み取りは続く）
  end
  Store->>JS: stopRead()
  JS->>Plugin: stopRead
  Plugin->>Camera: stopRead()
  Camera->>CSDK: stopScan()
  Camera-->>Plugin: onReadStateChange(camera, stopped)
  Plugin-->>Store: event readStateChange { camera, stopped }
```

## 3. 付属機器を探してつなぐ

`findDevices()` は探し終わったときに一覧で、`connect()` はつながったときに解決します。その間 `PluginCall` はプラグインが持ったまま待ちます（`ReaderCallback`）。

```mermaid
sequenceDiagram
  autonumber
  participant Store
  participant JS
  participant Plugin
  participant Device
  participant DSDK

  Store->>JS: requestPermissions({ permissions: ['bluetooth'] })
  Store->>JS: findDevices()
  JS->>Plugin: findDevices
  Plugin->>Plugin: bluetooth の権限を確認
  Plugin->>Device: findDevices(ReaderCallback)
  Device->>DSDK: discover(DiscoveryCallback)
  DSDK-->>Device: onFound(Peripheral) … 見つかるたび
  Device->>Device: DeviceSdkMapper.toDeviceInfo()
  DSDK-->>Device: onFinished()
  Device-->>Plugin: callback.onSuccess(List<DeviceInfo>)
  Plugin-->>Store: resolve { devices: [...] }

  Store->>JS: connect({ deviceId })
  JS->>Plugin: connect
  Plugin->>Device: connect(deviceId, ReaderCallback)
  Device->>DSDK: connect(address, ConnectionCallback)
  DSDK-->>Device: onConnected(address)
  Device-->>Plugin: onConnectionChange(connected)
  Plugin-->>Store: event connectionChange { connected, deviceId }
  Device-->>Plugin: callback.onSuccess()
  Plugin-->>Store: resolve
```

## 4. 付属機器で読み取る

```mermaid
sequenceDiagram
  autonumber
  participant Store
  participant Plugin
  participant Device
  participant DSDK

  Store->>Plugin: startRead({ source: 'device' })
  Plugin->>Device: startRead()
  alt つながっていない
    Device-->>Plugin: ReaderException(E_NOT_CONNECTED)
    Plugin-->>Store: reject
  else つながっている
    Device->>DSDK: startTrigger(DataCallback)
    Device-->>Plugin: onReadStateChange(device, reading)
    Plugin-->>Store: event readStateChange
    Plugin-->>Store: resolve
    DSDK-->>Device: onData(Payload)
    Device->>Device: DeviceSdkMapper.toReadResult(payload, deviceId)
    Device-->>Plugin: onReadResult
    Plugin-->>Store: event readResult { ..., source: 'device', deviceId }
  end
  Store->>Plugin: disconnect()
  Plugin->>Device: disconnect()
  Device->>Device: stopRead()（読み取り中なら）
  Device->>DSDK: stopTrigger()
  Device-->>Plugin: onReadStateChange(device, stopped)
  Device->>DSDK: disconnect()
  DSDK-->>Device: onDisconnected(address, REASON_USER)
  Device-->>Plugin: onConnectionChange(disconnected, requested)
  Plugin-->>Store: event connectionChange
```

## 5. SDK の切り替え（同時には使わない）

カメラで読み取り中に付属機器で開始すると、プラグインが先にカメラを止めます。JS には必ず「前の SDK の `stopped` → 次の SDK の `reading`」の順で届きます。

```mermaid
sequenceDiagram
  autonumber
  participant Store
  participant Plugin
  participant Camera
  participant Device

  Note over Camera: 読み取り中
  Store->>Plugin: startRead({ source: 'device' })
  Plugin->>Camera: isReading() → true
  Plugin->>Camera: stopRead()
  Camera-->>Plugin: onReadStateChange(camera, stopped)
  Plugin-->>Store: event readStateChange { camera, stopped }
  Plugin->>Device: startRead()
  Device-->>Plugin: onReadStateChange(device, reading)
  Plugin-->>Store: event readStateChange { device, reading }
  Plugin-->>Store: resolve
```

## 6. 電波切れ

付属機器の電波が切れると、SDK から `onDisconnected(REASON_LINK_LOST)` が届きます。読み取り中なら `stopped` を先に送り、続けて `connectionChange`（`linkLost`）を送ります。つなぎ直しは自動では行いません（画面が決めます）。

```mermaid
sequenceDiagram
  autonumber
  participant Store
  participant Plugin
  participant Device
  participant DSDK

  Note over Device: つながっていて、読み取り中
  DSDK-->>Device: onDisconnected(address, REASON_LINK_LOST)
  Device-->>Plugin: onReadStateChange(device, stopped)
  Plugin-->>Store: event readStateChange { device, stopped }
  Device->>Device: DeviceSdkMapper.toDisconnectReason() → linkLost
  Device-->>Plugin: onConnectionChange(disconnected, linkLost)
  Plugin-->>Store: event connectionChange { disconnected, reason: 'linkLost' }
  Store->>Store: 画面に「付属機器との接続が切れました」（E_LINK_LOST）
```

## 7. アプリが裏に回る・終わる

```mermaid
sequenceDiagram
  autonumber
  participant Android as Android（Activity）
  participant Plugin
  participant Camera
  participant Device
  participant Store

  Android->>Plugin: handleOnPause()（裏に回った）
  Plugin->>Camera: stopRead()
  Plugin->>Device: stopRead()（接続は保つ）
  Plugin-->>Store: event readStateChange { ..., stopped }（読み取り中だった SDK だけ）
  Note over Store: 前面に戻っても自動では再開しない
  Android->>Plugin: handleOnDestroy()（終わる）
  Plugin->>Camera: close()（止めるだけ）
  Plugin->>Device: close()（止めて、切断する）
```

## 8. 失敗（権限がない・未初期化）

画面が権限の確認を忘れても、プラグインが最後に止めます。

```mermaid
sequenceDiagram
  autonumber
  participant Store
  participant Plugin
  participant Camera

  Store->>Plugin: startRead({ source: 'camera' })
  alt camera の権限がない
    Plugin-->>Store: reject { code: 'PERMISSION_DENIED' }
  else initialize() がまだ
    Plugin->>Camera: startRead()
    Camera-->>Plugin: ReaderException(E_NOT_INITIALIZED)（CameraSdkMapper で変換）
    Plugin-->>Store: reject { code: 'E_NOT_INITIALIZED' }
  else source が camera / device 以外
    Plugin-->>Store: reject { code: 'E_INVALID_SOURCE' }
  end
```
