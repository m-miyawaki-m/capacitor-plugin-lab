package com.example.mockscanner.plugin;

import com.getcapacitor.Logger;

public class MockScanner {

    public String echo(String value) {
        Logger.info("Echo", value);
        return value;
    }
}
