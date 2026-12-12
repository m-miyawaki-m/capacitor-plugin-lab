# capacitor-mock-scanner

"Mock

## Install

To use npm

```bash
npm install capacitor-mock-scanner
````

To use yarn

```bash
yarn add capacitor-mock-scanner
```

Sync native files

```bash
npx cap sync
```

## API

<docgen-index>

* [`getSdkInfo()`](#getsdkinfo)
* [`initialize(...)`](#initialize)
* [`startScan(...)`](#startscan)
* [`stopScan()`](#stopscan)
* [`checkPermissions()`](#checkpermissions)
* [`requestPermissions()`](#requestpermissions)
* [`addListener('scanResult', ...)`](#addlistenerscanresult-)
* [`addListener('scanError', ...)`](#addlistenerscanerror-)
* [`addListener('scanStateChange', ...)`](#addlistenerscanstatechange-)
* [`removeAllListeners()`](#removealllisteners)
* [Interfaces](#interfaces)
* [Type Aliases](#type-aliases)

</docgen-index>

<docgen-api>
<!--Update the source file JSDoc comments and rerun docgen to update the docs below-->

### getSdkInfo()

```typescript
getSdkInfo() => any
```

**Returns:** <code>any</code>

--------------------


### initialize(...)

```typescript
initialize(options: { licenseKey: string; }) => any
```

| Param         | Type                                 |
| ------------- | ------------------------------------ |
| **`options`** | <code>{ licenseKey: string; }</code> |

**Returns:** <code>any</code>

--------------------


### startScan(...)

```typescript
startScan(options?: StartScanOptions | undefined) => any
```

カメラ権限がないときは PERMISSION_DENIED で reject する

| Param         | Type                                                          |
| ------------- | ------------------------------------------------------------- |
| **`options`** | <code><a href="#startscanoptions">StartScanOptions</a></code> |

**Returns:** <code>any</code>

--------------------


### stopScan()

```typescript
stopScan() => any
```

**Returns:** <code>any</code>

--------------------


### checkPermissions()

```typescript
checkPermissions() => any
```

**Returns:** <code>any</code>

--------------------


### requestPermissions()

```typescript
requestPermissions() => any
```

**Returns:** <code>any</code>

--------------------


### addListener('scanResult', ...)

```typescript
addListener(eventName: 'scanResult', listenerFunc: (event: ScanResultEvent) => void) => any
```

| Param              | Type                                                                            |
| ------------------ | ------------------------------------------------------------------------------- |
| **`eventName`**    | <code>'scanResult'</code>                                                       |
| **`listenerFunc`** | <code>(event: <a href="#scanresultevent">ScanResultEvent</a>) =&gt; void</code> |

**Returns:** <code>any</code>

--------------------


### addListener('scanError', ...)

```typescript
addListener(eventName: 'scanError', listenerFunc: (event: ScanErrorEvent) => void) => any
```

| Param              | Type                                                                          |
| ------------------ | ----------------------------------------------------------------------------- |
| **`eventName`**    | <code>'scanError'</code>                                                      |
| **`listenerFunc`** | <code>(event: <a href="#scanerrorevent">ScanErrorEvent</a>) =&gt; void</code> |

**Returns:** <code>any</code>

--------------------


### addListener('scanStateChange', ...)

```typescript
addListener(eventName: 'scanStateChange', listenerFunc: (event: ScanStateChangeEvent) => void) => any
```

| Param              | Type                                                                                      |
| ------------------ | ----------------------------------------------------------------------------------------- |
| **`eventName`**    | <code>'scanStateChange'</code>                                                            |
| **`listenerFunc`** | <code>(event: <a href="#scanstatechangeevent">ScanStateChangeEvent</a>) =&gt; void</code> |

**Returns:** <code>any</code>

--------------------


### removeAllListeners()

```typescript
removeAllListeners() => any
```

**Returns:** <code>any</code>

--------------------


### Interfaces


#### StartScanOptions

| Prop             | Type                | Description                 |
| ---------------- | ------------------- | --------------------------- |
| **`intervalMs`** | <code>number</code> | 結果を出す間隔（ミリ秒、100 以上）。既定 1000 |
| **`errorRate`**  | <code>number</code> | 1 回ごとにエラーを出す確率（0〜1）。既定 0.1  |


#### PermissionStatus

| Prop         | Type                                                        |
| ------------ | ----------------------------------------------------------- |
| **`camera`** | <code><a href="#permissionstate">PermissionState</a></code> |


#### ScanResultEvent

| Prop            | Type                                              | Description   |
| --------------- | ------------------------------------------------- | ------------- |
| **`value`**     | <code>string</code>                               |               |
| **`format`**    | <code><a href="#scanformat">ScanFormat</a></code> |               |
| **`scannedAt`** | <code>string</code>                               | ISO 8601（UTC） |


#### PluginListenerHandle

| Prop         | Type                      |
| ------------ | ------------------------- |
| **`remove`** | <code>() =&gt; any</code> |


#### ScanErrorEvent

| Prop          | Type                | Description                       |
| ------------- | ------------------- | --------------------------------- |
| **`code`**    | <code>string</code> | 読み取り中の一時的なエラー。例: E_SENSOR_TIMEOUT |
| **`message`** | <code>string</code> |                                   |


#### ScanStateChangeEvent

| Prop        | Type                                                          |
| ----------- | ------------------------------------------------------------- |
| **`state`** | <code><a href="#scannerstatename">ScannerStateName</a></code> |


### Type Aliases


#### PermissionState

<code>'prompt' | 'prompt-with-rationale' | 'granted' | 'denied'</code>


#### ScanFormat

JS に出す形式名。SDK 固有の enum 名（QR_CODE など）はここに出さない。

<code>'qr' | 'ean13' | 'code128'</code>


#### ScannerStateName

<code>'idle' | 'scanning' | 'stopped'</code>

</docgen-api>
