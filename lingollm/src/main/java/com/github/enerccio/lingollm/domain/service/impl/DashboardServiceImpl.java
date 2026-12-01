package com.github.enerccio.lingollm.domain.service.impl;

import com.github.enerccio.lingollm.domain.collections.SrsDirection;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.service.DashboardService;
import com.github.enerccio.lingollm.domain.service.GlyphService;
import com.github.enerccio.lingollm.domain.service.GrammarService;
import com.github.enerccio.lingollm.domain.service.SrsService;
import com.github.enerccio.lingollm.domain.service.WordService;
import com.github.enerccio.llm.commons.domain.traits.CommonTxReadOnly;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.util.Date;
import java.util.List;

public class DashboardServiceImpl implements DashboardService {

    @Autowired
    private WordService wordService;

    @Autowired
    private GlyphService glyphService;

    @Autowired
    private GrammarService grammarService;

    @Override
    @CommonTxReadOnly
    public ReviewForecast forecast(Language language, Date now, int hours) throws Exception {
        int[] perHour = new int[Math.max(0, hours)];
        if (language == null || language.getId() == null) {
            return new ReviewForecast(0, 0, perHour, null);
        }
        Date until = new Date(now.getTime() + Duration.ofHours(hours).toMillis());
        int dueNow = 0;
        int dueNowReverse = 0;
        Date next = null;
        for (SrsService<?, ?> service : List.<SrsService<?, ?>>of(wordService, glyphService, grammarService)) {
            for (SrsDirection direction : SrsDirection.values()) {
                for (Date time : service.findReviewTimes(language, until, direction)) {
                    if (!time.after(now)) {
                        if (direction == SrsDirection.REVERSE) {
                            dueNowReverse++;
                        } else {
                            dueNow++;
                        }
                    } else {
                        int hour = (int) ((time.getTime() - now.getTime() - 1) / Duration.ofHours(1).toMillis());
                        if (hour >= 0 && hour < perHour.length) {
                            perHour[hour]++;
                        }
                    }
                }
                Date first = service.findNextReview(language, now, direction);
                if (first != null && (next == null || first.before(next))) {
                    next = first;
                }
            }
        }
        return new ReviewForecast(dueNow, dueNowReverse, perHour, next);
    }
}
