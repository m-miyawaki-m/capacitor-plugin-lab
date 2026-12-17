/**
 * 付属機器用 SDK（device-sdk.aar）を包むパッケージ。
 *
 * <p>付属機器用 SDK のクラス（{@code com.vendor.devicesdk.*}）を import してよいのは、このパッケージだけ。
 * SDK を差し替えるときに書き換えるのも、このパッケージの 2 つのクラスだけ。
 * <ul>
 *   <li>{@link com.example.vueproject261217.device.DeviceSdkAdapter}: SDK の呼び方（初期化・探す・つなぐ・読み取り）と、コールバックの受け方</li>
 *   <li>{@link com.example.vueproject261217.device.DeviceSdkMapper}: SDK の値（機器・形式名・時刻・切断理由・エラー番号）をプラグインの形に直す</li>
 * </ul>
 */
package com.example.vueproject261217.device;
