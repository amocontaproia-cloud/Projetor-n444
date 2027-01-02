package dev.lusecurity.hymini;

import android.os.*;
import android.util.Log;
import java.lang.ref.WeakReference;
import java.util.ArrayList;

/** Emulator-only Activity. Isolate Activity teardown from broadcast discovery storms. */
public final class CycleTest extends Main {
    private static final ArrayList<WeakReference<CycleTest>> retired = new ArrayList<>();
    private static int count;
    private static long cpu;
    @Override void search(String ip, boolean pairing) { /* no I/O in the lifecycle benchmark */ }
    @Override public void onCreate(Bundle state) {
        if (count==0) {
            getSharedPreferences("hy",0).edit().putBoolean("pin-v3",true).putBoolean("phone",true)
                .putBoolean("adb_keep",false).putString("token","fixture").apply();
            cpu = android.os.Process.getElapsedCpuTime();
        }
        super.onCreate(state);
        if (screen!=2) throw new AssertionError("Missing controller");
        int target = getIntent().getIntExtra("cycles",1000);
        getWindow().getDecorView().postOnAnimation(() -> {
            if (isFinishing() || isDestroyed()) return;
            count++;
            if (count==1 || count%100==0) {
                System.gc();
                System.runFinalization();
                System.gc();
                int retained = 0;
                for(WeakReference<CycleTest> r: retired) if (r.get()!=null) retained++;
                Log.i("HYBench","cycles="+count+" cpu_ms="+(android.os.Process.getElapsedCpuTime()-cpu)
                    +" pss_kib="+Debug.getPss()+" retained="+retained);
            }
            if (count<target) recreate();
            else {
                getWindow().getDecorView().postDelayed(() -> {
                    System.gc();
                    System.runFinalization();
                    System.gc();
                    int alive=0;
                    for (WeakReference<CycleTest> ref:retired) if(ref.get()!=null) alive++;
                    Log.i("HYBench","settled pss_kib="+Debug.getPss()+" retained="+alive);
                    finish();
                },5000);
            }
        });
    }
    @Override protected void onDestroy() {
        super.onDestroy();
        retired.add(new WeakReference<>(this));
        if (isFinishing()) Log.i("HYBench","DONE="+retired.size());
    }
}
