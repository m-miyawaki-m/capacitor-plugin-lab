// Java: externalreader/ReaderSource.java

/**
 * どちらの SDK で読み取るか。
 *
 * - `camera`: カメラ用 SDK（Java の `CameraSdkAdapter`）
 * - `device`: 付属機器用 SDK（Java の `DeviceSdkAdapter`）。先に `connect()` が要る
 *
 * 2 つを同時には使わない。別の SDK で `startRead()` すると、今の SDK は自動で止まる。
 */
export type ReaderSource = 'camera' | 'device'

/** すべての `ReaderSource`（画面で順に初期化するときなどに使う） */
export const READER_SOURCES: readonly ReaderSource[] = ['camera', 'device']
