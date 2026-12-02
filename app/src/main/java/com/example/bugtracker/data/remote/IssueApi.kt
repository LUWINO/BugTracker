package com.example.bugtracker.data.remote

import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface IssueApi {

    /** Returns every issue (including deleted tombstones) changed after [sinceRevision]. */
    @GET("issues")
    suspend fun getIssues(@Query("since") sinceRevision: Long): List<IssueDto>

    /** Create-or-update. PUT is idempotent, so a retried request is safe. */
    @PUT("issues/{id}")
    suspend fun putIssue(@Path("id") id: String, @Body issue: IssueDto): IssueDto

    @DELETE("issues/{id}")
    suspend fun deleteIssue(@Path("id") id: String): Response<Unit>
}
