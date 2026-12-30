package com.github.panwaramit.easy.groczy.publish

import de.hybris.platform.catalog.CatalogService
import de.hybris.platform.cms2.model.contents.ContentCatalogModel
import de.hybris.platform.commerceservices.setup.SetupSyncJobService
import de.hybris.platform.cronjob.enums.CronJobResult
import de.hybris.platform.solrfacetsearch.config.FacetSearchConfig
import de.hybris.platform.solrfacetsearch.config.FacetSearchConfigService
import de.hybris.platform.solrfacetsearch.config.exceptions.FacetConfigServiceException
import de.hybris.platform.solrfacetsearch.indexer.IndexerService
import de.hybris.platform.solrfacetsearch.indexer.exceptions.IndexerException
import groovy.transform.CompileStatic
import jakarta.annotation.Resource
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/** Puts a catalog online and builds a search index. */
@CompileStatic
class Publisher {

    private static final Logger LOG = LoggerFactory.getLogger(Publisher)

    @Resource
    SetupSyncJobService setupSyncJobService

    @Resource
    IndexerService indexerService

    @Resource
    CatalogService catalogService

    @Resource
    FacetSearchConfigService facetSearchConfigService

    /**
     * From Staged to Online. The job for it is created the first time. Pages refer to products: knowing the jobs of the
     * catalogs that are online already, SAP Commerce lets an online page point to the online product.
     */
    boolean synchronise(String catalog, Set<String> earlier) {
        if (catalogService.getCatalogForId(catalog) instanceof ContentCatalogModel) {
            setupSyncJobService.createContentCatalogSyncJob(catalog)
            if (earlier) {
                setupSyncJobService.assignDependentSyncJobs(catalog, earlier)
            }
        } else {
            setupSyncJobService.createProductCatalogSyncJob(catalog)
        }
        CronJobResult result = setupSyncJobService.executeCatalogSyncJob(catalog)?.result
        LOG.info('Catalog {}: {}', catalog, result)
        return result == CronJobResult.SUCCESS
    }

    /** Builds the index anew. A shop without this index is no error: the search can come from somewhere else. */
    boolean index(String name) {
        FacetSearchConfig config = configOf(name)
        if (config == null) {
            LOG.info('There is no search index {}, so nothing to build', name)
            return true
        }
        try {
            indexerService.performFullIndex(config)
            LOG.info('Search index {}: built', name)
            return true
        } catch (IndexerException e) {
            LOG.error('Search index {}: not built', name, e)
            return false
        }
    }

    private FacetSearchConfig configOf(String name) {
        try {
            return facetSearchConfigService.getConfiguration(name)
        } catch (FacetConfigServiceException ignored) {
            return null
        }
    }
}
