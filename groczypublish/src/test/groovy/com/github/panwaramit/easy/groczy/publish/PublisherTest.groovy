package com.github.panwaramit.easy.groczy.publish

import de.hybris.platform.catalog.CatalogService
import de.hybris.platform.catalog.model.CatalogModel
import de.hybris.platform.cms2.model.contents.ContentCatalogModel
import de.hybris.platform.commerceservices.setup.SetupSyncJobService
import de.hybris.platform.cronjob.enums.CronJobResult
import de.hybris.platform.cronjob.enums.CronJobStatus
import de.hybris.platform.servicelayer.cronjob.PerformResult
import de.hybris.platform.solrfacetsearch.config.FacetSearchConfig
import de.hybris.platform.solrfacetsearch.config.FacetSearchConfigService
import de.hybris.platform.solrfacetsearch.config.exceptions.FacetConfigServiceException
import de.hybris.platform.solrfacetsearch.indexer.IndexerService
import de.hybris.platform.solrfacetsearch.indexer.exceptions.IndexerException
import spock.lang.Specification

/** A half-published shop must not look published. */
class PublisherTest extends Specification {

    def sync = Mock(SetupSyncJobService)
    def indexer = Mock(IndexerService)
    def catalogs = Stub(CatalogService)
    def configs = Stub(FacetSearchConfigService)
    def publisher = new Publisher(setupSyncJobService: sync, indexerService: indexer, catalogService: catalogs, facetSearchConfigService: configs)

    def "a failed synchronisation is reported"() {
        given:
        catalogs.getCatalogForId('products') >> Stub(CatalogModel)

        when:
        def done = publisher.synchronise('products', [] as Set)

        then:
        1 * sync.createProductCatalogSyncJob('products')
        1 * sync.executeCatalogSyncJob('products') >> new PerformResult(result, CronJobStatus.FINISHED)
        done == expected

        where:
        result                || expected
        CronJobResult.SUCCESS || true
        CronJobResult.ERROR   || false
    }

    def "a catalog with pages gets the job for pages"() {
        given:
        catalogs.getCatalogForId('pages') >> Stub(ContentCatalogModel)

        when:
        publisher.synchronise('pages', ['products'] as Set)

        then:
        1 * sync.createContentCatalogSyncJob('pages')
        1 * sync.assignDependentSyncJobs('pages', ['products'] as Set)
        0 * sync.createProductCatalogSyncJob(_)
    }

    def "an index that fails is reported"() {
        given:
        def config = Stub(FacetSearchConfig)
        configs.getConfiguration('index') >> config
        indexer.performFullIndex(config) >> { throw new IndexerException('Solr is down') }

        expect:
        !publisher.index('index')
    }

    def "a shop without the index is no error"() {
        given:
        configs.getConfiguration('index') >> { throw new FacetConfigServiceException('unknown') }

        when:
        def done = publisher.index('index')

        then:
        done
        0 * indexer._
    }
}
