/**
 * ExternalReader プラグイン（Capacitor との境界と、2 つの SDK に共通の型）。
 *
 * <h2>全体の形</h2>
 * <pre>
 *   Vue（src/externalreader/ の ExternalReaderPlugin.ts）
 *   ════════ Capacitor Bridge ════════
 *   ExternalReaderPlugin            … JS の呼び出しを受け、イベントを JS に送る（このパッケージ）
 *     ├ ReaderAdapter（共通の形）
 *     │   ├ camera.CameraSdkAdapter  … カメラ用 SDK を包む   ─ camera.CameraSdkMapper で変換
 *     │   └ device.DeviceSdkAdapter  … 付属機器用 SDK を包む ─ device.DeviceSdkMapper で変換
 *     └ ReaderListener               … アダプター → プラグインへの知らせ
 * </pre>
 *
 * <h2>JS との対応（名前は 1 対 1）</h2>
 * JS に出る型は、Java のクラス名と TypeScript の型名・ファイル名が同じ。
 * <table>
 *   <caption>Java と TypeScript の対応</caption>
 *   <tr><th>Java（このパッケージ）</th><th>TypeScript（src/externalreader/）</th></tr>
 *   <tr><td>{@link com.example.vueproject261217.externalreader.ExternalReaderPlugin}</td><td>ExternalReaderPlugin.ts</td></tr>
 *   <tr><td>{@link com.example.vueproject261217.externalreader.ReaderSource}</td><td>ReaderSource.ts</td></tr>
 *   <tr><td>{@link com.example.vueproject261217.externalreader.ReaderException}</td><td>ReaderException.ts</td></tr>
 *   <tr><td>{@link com.example.vueproject261217.externalreader.ReadResult}</td><td>ReadResult.ts</td></tr>
 *   <tr><td>{@link com.example.vueproject261217.externalreader.ReadError}</td><td>ReadError.ts</td></tr>
 *   <tr><td>{@link com.example.vueproject261217.externalreader.ReadStateChange}</td><td>ReadStateChange.ts</td></tr>
 *   <tr><td>{@link com.example.vueproject261217.externalreader.ConnectionChange}</td><td>ConnectionChange.ts</td></tr>
 *   <tr><td>{@link com.example.vueproject261217.externalreader.DeviceInfo}</td><td>DeviceInfo.ts</td></tr>
 *   <tr><td>{@link com.example.vueproject261217.externalreader.SdkInfo}</td><td>SdkInfo.ts</td></tr>
 * </table>
 * {@link com.example.vueproject261217.externalreader.ReaderAdapter}・
 * {@link com.example.vueproject261217.externalreader.ReaderListener}・
 * {@link com.example.vueproject261217.externalreader.ReaderCallback} はネイティブの中だけで使う（JS には出ない）。
 *
 * <h2>このパッケージに書かないもの</h2>
 * SDK のクラス（{@code com.vendor.*}）は import しない。SDK を知っているのは camera / device パッケージだけ。
 */
package com.example.vueproject261217.externalreader;
