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
        String order = " order by " + ("popular".equals(sort)
                ? "((select count(v) from ArticleView v where v.article.id = a.id"
                  + " and v.createdAt >= :since and v.createdAt <= :asOf)"
                  + " + 3L * (select count(l) from ArticleLike l where l.article.id = a.id"
                  + " and l.createdAt >= :since and l.createdAt <= :asOf)"
                  + " + 5L * (select count(c) from Comment c where c.article.id = a.id"
                  + " and c.hidden = false and c.adminHiddenAt is null and c.createdAt >= :since and c.createdAt <= :asOf)) desc, " : "")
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
}
