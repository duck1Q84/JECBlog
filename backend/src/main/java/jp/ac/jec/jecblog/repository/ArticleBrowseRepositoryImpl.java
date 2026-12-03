package jp.ac.jec.jecblog.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import java.util.*;
import jp.ac.jec.jecblog.entity.*;
import org.springframework.data.domain.*;

// Spring Data fragment: parameterized JPQL, no vendor-specific SQL or in-memory pagination.
public class ArticleBrowseRepositoryImpl implements ArticleBrowseRepository {
    @PersistenceContext private EntityManager em;

    @Override
    public Page<Article> browsePublished(String keyword, String category, List<String> tags,
                                         String sort, Pageable page, java.time.LocalDateTime asOf) {
        StringBuilder where = new StringBuilder(" where a.adminDeletedAt is null and a.status = :status");
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("status", ArticleStatus.PUBLISHED);
        if (!keyword.isEmpty()) {
            where.append(" and (a.title like :keyword escape '!' or a.content like :keyword escape '!')");
            params.put("keyword", "%" + keyword.replace("!", "!!").replace("%", "!%")
                    .replace("_", "!_").replace("[", "![") + "%");
        }
        if (category != null) {
            where.append(" and a.category.slug = :category");
            params.put("category", category);
        }
        // Separate EXISTS predicates implement AND without duplicating article rows/counts.
        for (int i = 0; i < tags.size(); i++) {
            where.append(" and exists (select t.id from Article matched join matched.tags t")
                    .append(" where matched.id = a.id and t.slug = :tag").append(i).append(")");
            params.put("tag" + i, tags.get(i));
        }
        String order = " order by " + ("popular".equals(sort) ? score(true) + " desc, " : "")
                + "a.createdAt desc, a.id desc";
        TypedQuery<Article> query = em.createQuery("select a from Article a join fetch a.author"
                + " left join fetch a.category" + where + order, Article.class);
        TypedQuery<Long> count = em.createQuery("select count(a) from Article a" + where, Long.class);
        params.forEach((key, value) -> { query.setParameter(key, value); count.setParameter(key, value); });
        if ("popular".equals(sort)) {
            query.setParameter("since", asOf.minusDays(30));
            query.setParameter("asOf", asOf);
        }
        List<Article> content = query.setFirstResult(Math.toIntExact(page.getOffset()))
                .setMaxResults(page.getPageSize()).getResultList();
        // Fetch tags in one extra query AFTER pagination, avoiding collection-fetch pagination.
        if (!content.isEmpty()) {
            em.createQuery("select distinct a from Article a left join fetch a.tags where a.id in :ids", Article.class)
                    .setParameter("ids", content.stream().map(Article::getId).toList()).getResultList();
        }
        return new PageImpl<>(content, page, count.getSingleResult());
    }

    @Override
    public List<RankedArticle> rankPublished(java.time.LocalDateTime since, java.time.LocalDateTime asOf, int limit) {
        boolean bounded = since != null;
        TypedQuery<Object[]> query = em.createQuery("select a.id, " + views(bounded) + ", " + likes(bounded)
                + ", " + comments(bounded) + " from Article a where a.adminDeletedAt is null and a.status = :status"
                + " order by " + score(bounded) + " desc, a.createdAt desc, a.id desc", Object[].class)
                .setParameter("status", ArticleStatus.PUBLISHED).setParameter("asOf", asOf);
        if (bounded) query.setParameter("since", since);
        List<Object[]> rows = query.setMaxResults(limit).getResultList();
        if (rows.isEmpty()) return List.of();
        Map<Long, Article> loaded = new HashMap<>();
        em.createQuery("select distinct a from Article a join fetch a.author left join fetch a.category"
                        + " left join fetch a.tags where a.id in :ids", Article.class)
                .setParameter("ids", rows.stream().map(r -> (Long) r[0]).toList())
                .getResultList().forEach(a -> loaded.put(a.getId(), a));
        return rows.stream().map(r -> new RankedArticle(loaded.get((Long) r[0]),
                ((Number) r[1]).longValue(), ((Number) r[2]).longValue(), ((Number) r[3]).longValue())).toList();
    }

    // Popularity = views + 3 x likes + 5 x visible comments, counted by event time up to asOf.
    // The TOP "popular" sort and the ranking both use this single definition.
    private static String score(boolean bounded) {
        return "(" + views(bounded) + " + 3L * " + likes(bounded) + " + 5L * " + comments(bounded) + ")";
    }

    private static String views(boolean bounded) { return activity("ArticleView", "", bounded); }

    private static String likes(boolean bounded) { return activity("ArticleLike", "", bounded); }

    private static String comments(boolean bounded) {
        return activity("Comment", " and x.hidden = false and x.adminHiddenAt is null", bounded);
    }

    private static String activity(String entity, String condition, boolean bounded) {
        return "(select count(x) from " + entity + " x where x.article.id = a.id" + condition
                + (bounded ? " and x.createdAt >= :since" : "") + " and x.createdAt <= :asOf)";
    }
}
