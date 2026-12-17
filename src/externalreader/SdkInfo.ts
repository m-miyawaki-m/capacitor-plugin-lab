// Java: externalreader/SdkInfo.java

/** 2 つの SDK のバージョン（`getSdkInfo()` の戻り値）。空実装でビルドしたときは `-stub` で終わる。 */
export interface SdkInfo {
  camera: string
  device: string
}
