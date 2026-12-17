// Java: externalreader/DeviceInfo.java

/** 見つかった付属機器（`findDevices()` の戻り値の要素）。 */
export interface DeviceInfo {
  /** `connect()` に渡す ID（BLE のアドレスなど） */
  deviceId: string
  /** 機器の名前 */
  name: string
  /** 電波の強さ（dBm。0 に近いほど強い） */
  rssi: number
}
