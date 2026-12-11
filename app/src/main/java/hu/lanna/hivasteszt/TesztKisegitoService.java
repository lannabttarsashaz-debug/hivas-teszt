package hu.lanna.hivasteszt;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/**
 * Üres kisegítő szolgáltatás. Semmit nem csinál, csak a jelenléte miatt
 * engedi az Android, hogy az app hívás közben is használja a mikrofont.
 */
public class TesztKisegitoService extends AccessibilityService {
    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override
    public void onInterrupt() { }
}
