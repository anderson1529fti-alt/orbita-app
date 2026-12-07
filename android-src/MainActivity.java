package __PACKAGE__;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;

/**
 * 6.1 · La pantalla de Órbita, de Android de principio a fin: ya no es la de Capacitor (que montaba una vista web debajo de
 * todo). Lo que hace al abrirse, al volver y al cerrarse lo lleva [Anfitrion].
 */
public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // (de la pantalla de inicio de Android al tema de la app, como hacía Capacitor)
        getApplication().setTheme(R.style.AppTheme_NoActionBar);
        setTheme(R.style.AppTheme_NoActionBar);
        // (8.1 · de cero, no vuelta a crear por Android: la animación de entrada puede salir)
        Anfitrion.create(this, savedInstanceState == null);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        Anfitrion.newIntent(this, intent);
    }

    @Override
    public void onResume() {
        super.onResume();
        Anfitrion.resume(this);
    }

    @Override
    public void onPause() {
        super.onPause();
        Anfitrion.pause(this);
    }

    @Override
    public void onDestroy() {
        Anfitrion.destroy(this);
        super.onDestroy();
    }
}
