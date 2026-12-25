package com.meao.launcher;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** 自动车机模式：蓝牙连上/断开时自动开关免打扰（Do Not Disturb）。 */
public class CarModeReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (!CarMode.isAuto(context)) return;
        SharedPreferences sp = context.getSharedPreferences(CarMode.PREFS, Context.MODE_PRIVATE);
        String action = intent.getAction();
        boolean connected = BluetoothDevice.ACTION_ACL_CONNECTED.equals(action);
        boolean disconnected = BluetoothDevice.ACTION_ACL_DISCONNECTED.equals(action);
        if (connected) {
            sp.edit().putBoolean(CarMode.KEY_ACTIVE, true).apply();
            CarMode.setDnd(context, true);
        } else if (disconnected && sp.getBoolean(CarMode.KEY_ACTIVE, false)) {
            sp.edit().putBoolean(CarMode.KEY_ACTIVE, false).apply();
            CarMode.setDnd(context, false);
        }
    }
}
