package com.example.mockble.sdk;

/** この SDK 独自のコードの種類。端末カメラの SDK（BarcodeFormat）とは名前も種類も違う。プラグインの外へは出さない。 */
public enum Symbology {
    QR,
    EAN13,
    CODE128,
    DATA_MATRIX
}
