/**
 * カメラ用 SDK（camera-sdk.aar）を包むパッケージ。
 *
 * <p>カメラ用 SDK のクラス（{@code com.vendor.camerasdk.*}）を import してよいのは、このパッケージだけ。
 * SDK を差し替えるときに書き換えるのも、このパッケージの 2 つのクラスだけ。
 * <ul>
 *   <li>{@link com.example.vueproject261217.camera.CameraSdkAdapter}: SDK の呼び方（初期化・開始・停止）と、コールバックの受け方</li>
 *   <li>{@link com.example.vueproject261217.camera.CameraSdkMapper}: SDK の値（形式の番号・時刻・エラー番号）をプラグインの形に直す</li>
 * </ul>
 */
package com.example.vueproject261217.camera;
