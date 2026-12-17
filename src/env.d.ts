/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** カメラ用 SDK のライセンスキー。APK に埋め込まれるので秘密にはならない。 */
  readonly VITE_CAMERA_SDK_LICENSE_KEY?: string
  /** 付属機器用 SDK のライセンスキー。 */
  readonly VITE_DEVICE_SDK_LICENSE_KEY?: string
}
