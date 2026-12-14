package io.github.pronze.sba.utils;

import io.github.pronze.sba.SBA;
import io.github.pronze.sba.config.SBAConfig;
import org.screamingsandals.lib.utils.annotations.Service;
import org.screamingsandals.lib.utils.annotations.methods.OnPostEnable;
import org.spongepowered.configurate.serialize.SerializationException;

@Service
public class FirstStartConfigReplacer {
    @OnPostEnable
    public void onPostEnable() {
        if (SBA.isBroken()) return;
        var config = SBAConfig.getInstance();
        if (!config.node("first_start").getBoolean(true)) return;

        // 0.3 uses its own configuration schema. Never replace its settings or restart it.
        try {
            config.node("first_start").set(false);
            config.node("autoset-bw-config").set(false);
            config.upgrade();
        } catch (SerializationException e) {
            Logger.error("Could not save SBA's first-start settings", e);
        }
    }
}
