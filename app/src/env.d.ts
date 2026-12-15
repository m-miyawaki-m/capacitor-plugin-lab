/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** 端末カメラのダミー SDK のライセンスキー（MOCK- で始まる）。APK に埋め込まれるので秘密にはならない。 */
  readonly VITE_SCANNER_LICENSE_KEY?: string
  /** 外部（BLE）カメラのダミー SDK のライセンスキー（BLE- で始まる）。SDK ごとに別のキー。 */
  readonly VITE_EXTERNAL_SCANNER_LICENSE_KEY?: string
}
