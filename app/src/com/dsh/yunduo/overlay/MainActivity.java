package com.dsh.yunduo.overlay;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF101822);
        root.setPadding(40, 40, 40, 40);

        TextView title = new TextView(this);
        title.setText("云朵续航空中显示");
        title.setTextColor(Color.WHITE);
        title.setTextSize(28);
        root.addView(title);

        TextView info = new TextView(this);
        info.setText("直接读取原车 CarPropertyManager 的电池与里程数据，"
                + "由本应用计算动态续航与当日能耗。\n\n"
                + "悬浮窗已启动。显示位置：原厂桌面右上角状态栏下方。\n"
                + "数据源：原车 VHAL（不依赖任何第三方桌面）。");
        info.setTextColor(0xFFC5D4E8);
        info.setTextSize(18);
        info.setPadding(0, 20, 0, 0);
        root.addView(info);
        setContentView(root);

        Intent svc = new Intent(this, OverlayService.class);
        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(svc);
        } else {
            startService(svc);
        }
    }
}
