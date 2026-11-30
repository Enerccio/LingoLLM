package com.github.enerccio.lingollm.domain.repository.impl;

import com.github.enerccio.lingollm.domain.model.impl.DailyStatistic;
import com.github.enerccio.lingollm.domain.model.impl.Language;
import com.github.enerccio.lingollm.domain.repository.DailyStatisticRepository;
import com.github.enerccio.llm.commons.domain.security.model.User;

import java.time.LocalDate;
import java.util.List;

public class JpaDailyStatisticRepository extends JpaLanguageBoundRepository<DailyStatistic>
        implements DailyStatisticRepository {

    private static final String WHERE = " e WHERE e.deleted = false AND e.owner.id = :owner AND e.language.id = :language";

    @Override
    protected Class<DailyStatistic> getEntityClass() {
        return DailyStatistic.class;
    }

    @Override
    public List<DailyStatistic> findDays(User user, Language language, LocalDate from, LocalDate to) throws Exception {
        List<DailyStatistic> days = entityManager.createQuery("SELECT e FROM DailyStatistic" + WHERE
                        + " AND e.day >= :from AND e.day <= :to ORDER BY e.day, e.id", DailyStatistic.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .setParameter("from", from)
                .setParameter("to", to)
                .getResultList();
        for (DailyStatistic day : days) {
            hydrate(day);
        }
        return days;
    }

    @Override
    public List<LocalDate> findLoginDays(User user, Language language) throws Exception {
        return entityManager.createQuery("SELECT DISTINCT e.day FROM DailyStatistic" + WHERE
                        + " AND e.logins > 0 ORDER BY e.day DESC", LocalDate.class)
                .setParameter("owner", user.getId())
                .setParameter("language", language.getId())
                .getResultList();
    }

}
