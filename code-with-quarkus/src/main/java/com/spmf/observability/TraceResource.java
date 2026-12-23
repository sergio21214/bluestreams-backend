package com.spmf.observability;

import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.DefaultValue;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

@Path("/admin/system/traces")
@RolesAllowed("ADMIN")
@Produces(MediaType.APPLICATION_JSON)
public class TraceResource {

    @Inject
    TraceArchiveService traceService;

    @GET
    public List<TraceModels.TraceSummary> list(
            @QueryParam("limit") @DefaultValue("20") int limit,
            @QueryParam("service") String service,
            @QueryParam("name") String name,
            @QueryParam("minDurationMs") @DefaultValue("0") long minDurationMs
    ) {
        return traceService.list(service, name, minDurationMs, limit);
    }

    @GET
    @Path("/{traceId}")
    public Response detail(@PathParam("traceId") String traceId) {
        TraceModels.TraceDetail detail = traceService.detail(traceId);

        if (detail == null) {
            return Response.status(Response.Status.NOT_FOUND).build();
        }

        return Response.ok(detail).build();
    }
}
