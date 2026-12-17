package bg.voyager.bridge;

import android.content.Context;
import android.content.res.Configuration;
import android.os.LocaleList;
import java.util.Locale;

final class LocaleSupport {
    static Context localized(Context base) {
        String lang = base.getSharedPreferences(ScannerService.PREFS, Context.MODE_PRIVATE)
                .getString("language", "system");
        Locale device = android.content.res.Resources.getSystem().getConfiguration().getLocales().get(0);
        Locale selected = "system".equals(lang) ? device : Locale.forLanguageTag(lang);
        if (!"cs".equals(selected.getLanguage())) selected = Locale.ENGLISH;
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocales(new LocaleList(selected));
        return base.createConfigurationContext(config);
    }
    static String text(Context base, int id, Object... args) {
        return localized(base).getString(id, args);
    }
}
