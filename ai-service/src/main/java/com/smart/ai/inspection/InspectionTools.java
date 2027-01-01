package com.smart.ai.inspection;

import org.springaicommunity.mcp.annotation.McpTool;
import org.springaicommunity.mcp.annotation.McpToolParam;
import org.springframework.stereotype.Component;

@Component
public class InspectionTools {

    private final InventoryInspectionClient inventoryClient;
    private final OrderInspectionClient orderClient;
    private final CatalogInspectionClient catalogClient;
    private final CatalogMaintenanceClient maintenanceClient;

    public InspectionTools(
            InventoryInspectionClient inventoryClient,
            OrderInspectionClient orderClient,
            CatalogInspectionClient catalogClient,
            CatalogMaintenanceClient maintenanceClient
    ) {
        this.inventoryClient = inventoryClient;
        this.orderClient = orderClient;
        this.catalogClient = catalogClient;
        this.maintenanceClient = maintenanceClient;
    }

    @McpTool(
            description = "Inspect inventory consumption and stock coverage days",
            generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, openWorldHint = false)
    )
    public InventoryRiskResponse inventoryRisks(
            @McpToolParam(description = "Consumption window in days, from 1 to 30; default 7") Integer days,
            @McpToolParam(description = "Maximum records, from 1 to 5; default 5") Integer limit
    ) {
        return inventoryClient.risks(days == null ? 7 : days, limit == null ? 5 : limit);
    }

    @McpTool(
            description = "Inspect pending after-sale requests and their waiting time",
            generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, openWorldHint = false)
    )
    public AfterSaleBacklogResponse afterSaleBacklog(
            @McpToolParam(description = "Stale threshold in hours, from 1 to 168; default 24") Integer staleHours,
            @McpToolParam(description = "Maximum records, from 1 to 5; default 5") Integer limit
    ) {
        return orderClient.afterSales(staleHours == null ? 24 : staleHours, limit == null ? 5 : limit);
    }

    @McpTool(
            description = "Compare on-shelf products in MySQL with Elasticsearch documents and pending outbox events",
            generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = true, openWorldHint = false)
    )
    public SearchConsistencyResponse searchConsistency() {
        return catalogClient.searchConsistency();
    }

    @McpTool(
            description = "Rebuild the Elasticsearch product index from MySQL with an instance-level lock",
            generateOutputSchema = true,
            annotations = @McpTool.McpAnnotations(readOnlyHint = false, destructiveHint = true, idempotentHint = true, openWorldHint = false)
    )
    public ReindexResponse reindexProducts() {
        return maintenanceClient.reindex().data();
    }
}
