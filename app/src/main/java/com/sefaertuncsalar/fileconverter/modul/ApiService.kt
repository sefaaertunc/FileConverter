package com.sefaertuncsalar.fileconverter.modul

import okhttp3.MultipartBody
import okhttp3.RequestBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.Part

interface ApiService {

    @Multipart
    @POST("convert")
    suspend fun convert(
        @Part file: MultipartBody.Part,
        @Part("target") target: RequestBody
    ): retrofit2.Response<ResponseBody>

    @POST("auth/register")
    suspend fun register(
        @Body body: RegisterRequest
    ): Response<AuthResponse>

    @POST("auth/login")
    suspend fun login(
        @Body body: LoginRequest
    ): Response<AuthResponse>


}
