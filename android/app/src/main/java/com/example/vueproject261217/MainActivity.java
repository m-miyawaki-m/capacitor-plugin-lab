package com.example.vueproject261217;

import android.os.Bundle;
import com.example.vueproject261217.externalreader.ExternalReaderPlugin;
import com.getcapacitor.BridgeActivity;

/**
 * アプリの画面（WebView を 1 枚持つだけの Activity）。
 *
 * <p>ExternalReader プラグインはアプリの中に直接置いたクラスなので、npm のプラグインのように
 * {@code npx cap sync} で自動登録されない。ここで {@link #registerPlugin(Class)} を呼んで登録する。
 * 登録は {@code super.onCreate()} より前に行うこと（後だと JS から見つからない）。
 */
public class MainActivity extends BridgeActivity {

    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(ExternalReaderPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
