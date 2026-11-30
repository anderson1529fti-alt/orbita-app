package __PACKAGE__;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 6.1 · Una petición a [OrbitaUiPlugin] con sus datos y su respuesta (lo que antes era la llamada de Capacitor, cuando la
 * parte web le pedía cosas a Android). Desde que Órbita no tiene parte web solo la usan las pruebas del emulador (y el
 * diagnóstico), por la página de pruebas ([Pruebas]). Lee los datos con las mismas reglas que Capacitor.
 */
public class Llamada {

    /** Lo que se contesta: «ok» y los datos (un objeto, nada, o el texto del error). */
    public interface Respuesta {
        void llega(boolean ok, Object datos);
    }

    private final JSObject data;
    private final Respuesta respuesta;
    private boolean hecha = false;

    public Llamada(JSObject data, Respuesta respuesta) {
        this.data = data != null ? data : new JSObject();
        this.respuesta = respuesta;
    }

    public JSObject getData() {
        return data;
    }

    public String getString(String name) {
        return getString(name, null);
    }

    public String getString(String name, String defaultValue) {
        Object v = data.opt(name);
        return v instanceof String ? (String) v : defaultValue;
    }

    public Integer getInt(String name) {
        return getInt(name, null);
    }

    public Integer getInt(String name, Integer defaultValue) {
        Object v = data.opt(name);
        return v instanceof Integer ? (Integer) v : defaultValue;
    }

    public Long getLong(String name) {
        return getLong(name, null);
    }

    public Long getLong(String name, Long defaultValue) {
        Object v = data.opt(name);
        if (v instanceof Long) return (Long) v;
        if (v instanceof Integer) return ((Integer) v).longValue();
        return defaultValue;
    }

    public Double getDouble(String name) {
        return getDouble(name, null);
    }

    public Double getDouble(String name, Double defaultValue) {
        Object v = data.opt(name);
        if (v instanceof Double) return (Double) v;
        if (v instanceof Float) return ((Float) v).doubleValue();
        if (v instanceof Integer) return ((Integer) v).doubleValue();
        if (v instanceof Long) return ((Long) v).doubleValue();
        return defaultValue;
    }

    public Boolean getBoolean(String name) {
        return getBoolean(name, null);
    }

    public Boolean getBoolean(String name, Boolean defaultValue) {
        Object v = data.opt(name);
        return v instanceof Boolean ? (Boolean) v : defaultValue;
    }

    public JSObject getObject(String name) {
        return getObject(name, null);
    }

    public JSObject getObject(String name, JSObject defaultValue) {
        Object v = data.opt(name);
        if (v instanceof JSONObject) {
            try {
                return JSObject.fromJSONObject((JSONObject) v);
            } catch (JSONException e) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    public JSArray getArray(String name) {
        return getArray(name, null);
    }

    public JSArray getArray(String name, JSArray defaultValue) {
        Object v = data.opt(name);
        if (v instanceof JSONArray) {
            try {
                JSONArray a = (JSONArray) v;
                List<Object> items = new ArrayList<>();
                for (int i = 0; i < a.length(); i++) items.add(a.get(i));
                return new JSArray(items.toArray());
            } catch (JSONException e) {
                return defaultValue;
            }
        }
        return defaultValue;
    }

    public void resolve() {
        fin(true, null);
    }

    public void resolve(JSObject r) {
        fin(true, r);
    }

    public void reject(String msg) {
        fin(false, msg);
    }

    public void reject(String msg, String code) {
        fin(false, msg);
    }

    private void fin(boolean ok, Object datos) {
        synchronized (this) {
            if (hecha) return;
            hecha = true;
        }
        try {
            if (respuesta != null) respuesta.llega(ok, datos);
        } catch (Throwable ignored) {
        }
    }
}
