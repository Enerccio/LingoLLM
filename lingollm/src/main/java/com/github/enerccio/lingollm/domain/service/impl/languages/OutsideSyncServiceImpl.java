package com.github.enerccio.lingollm.domain.service.impl.languages;

import com.github.enerccio.lingollm.LingoLLMConfiguration;
import com.github.enerccio.lingollm.domain.collections.Languages;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.BunproService;
import com.github.enerccio.lingollm.domain.service.LanguageService;
import com.github.enerccio.lingollm.domain.service.OutsideSyncService;
import com.github.enerccio.lingollm.domain.service.WaniKaniService;
import com.github.enerccio.lingollm.domain.service.impl.ProfileRequestAttributes;
import com.github.enerccio.lingollm.ui.lang.languages.japanese.JapaneseSettings;
import com.github.enerccio.llm.commons.bound.ThreadCopyRequestAttributes.InRequestScope;
import com.github.enerccio.llm.commons.domain.traits.NoTx;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

public class OutsideSyncServiceImpl implements OutsideSyncService {

    private static final Logger log = LoggerFactory.getLogger(OutsideSyncServiceImpl.class);

    @Autowired
    private LanguageService languageService;

    @Autowired
    private WaniKaniService waniKaniService;

    @Autowired
    private BunproService bunproService;

    @Autowired
    private LingoLLMConfiguration configuration;

    @Override
    @NoTx
    public Round synchronizeAll() {
        List<Language> profiles;
        try {
            profiles = languageService.findAllOfEveryUser(Languages.JAPANESE);
        } catch (Exception e) {
            log.error("The profiles to synchronize with WaniKani and Bunpro could not be read", e);
            return new Round(0, 0, 1);
        }
        int waniKani = 0;
        int bunpro = 0;
        int failed = 0;
        for (Language profile : profiles) {
            Round round = synchronize(profile);
            waniKani += round.waniKani();
            bunpro += round.bunpro();
            failed += round.failed();
        }
        if (waniKani + bunpro + failed > 0) {
            log.info("Background synchronization: {} profiles with WaniKani, {} with Bunpro, {} failed", waniKani,
                    bunpro, failed);
        }
        return new Round(waniKani, bunpro, failed);
    }

    @Override
    @NoTx
    public Round synchronize(Language profile) {
        String waniKaniKey;
        String bunproKey;
        try {
            waniKaniKey = JapaneseSettings.getWaniKaniApiKey(profile, configuration);
            bunproKey = JapaneseSettings.getBunproApiKey(profile, configuration);
        } catch (RuntimeException e) {
            log.warn("The API keys of the profile {} could not be read: {}", profile.getUuid(), e.getMessage());
            return new Round(0, 0, 1);
        }
        if ((waniKaniKey == null && bunproKey == null) || profile.getOwner() == null) {
            return new Round(0, 0, 0);
        }
        int waniKani = 0;
        int bunpro = 0;
        int failed = 0;
        try (ProfileRequestAttributes attributes = new ProfileRequestAttributes("sync", profile.getOwner(), profile);
             InRequestScope _ = new InRequestScope(attributes)) {
            if (waniKaniKey != null) {
                if (run("WaniKani", profile, () -> waniKaniService.synchronize(profile, waniKaniKey))) {
                    waniKani++;
                } else {
                    failed++;
                }
            }
            if (bunproKey != null) {
                if (run("Bunpro", profile, () -> bunproService.synchronize(profile, bunproKey))) {
                    bunpro++;
                } else {
                    failed++;
                }
            }
        }
        return new Round(waniKani, bunpro, failed);
    }

    @FunctionalInterface
    private interface Sync {
        void run() throws Exception;
    }

    /** @return whether the synchronization went through (a failure is logged) */
    private static boolean run(String service, Language profile, Sync sync) {
        try {
            sync.run();
            return true;
        } catch (WaniKaniService.WaniKaniException | BunproService.BunproException e) {
            log.warn("Background {} synchronization of the profile {} failed: {}", service, profile.getUuid(),
                    e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info("Background {} synchronization of the profile {} interrupted", service, profile.getUuid());
        } catch (Exception e) {
            log.error("Background {} synchronization of the profile {} failed", service, profile.getUuid(), e);
        }
        return false;
    }

}
