package com.fitvenue.venue.repository;

import com.fitvenue.venue.es.VenueDoc;
import org.springframework.data.elasticsearch.repository.ElasticsearchRepository;

/**
 * 场馆 ES 仓库：全量重建（deleteAll/saveAll）与文档级 CRUD
 */
public interface VenueEsRepository extends ElasticsearchRepository<VenueDoc, String> {
}