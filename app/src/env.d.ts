/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** ダミー SDK のライセンスキー。APK に埋め込まれるので秘密にはならない。 */
  readonly VITE_SCANNER_LICENSE_KEY?: string
}
