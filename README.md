# Spring Boot TUS Upload with SeaweedFS

### Description:

> A sample Spring Boot application demonstrating resumable file uploads using the TUS protocol with SeaweedFS as the storage backend. 
> This project is intended for learning, experimentation, and as a reference implementation.

Features you could implement
- ✅ Create upload
- ✅ Resume interrupted uploads
- ✅ Upload progress
- ✅ Upload metadata
- ✅ File expiration
- ✅ Store chunks in SeaweedFS
- ✅ Download uploaded files
- ✅ Delete uploads
- ✅ Docker Compose for local development
- ✅ Integration tests


### Tus server configuration
S3 storage
Tusd can store files directly on AWS S3 or other compatible services, e.g. Minio. 
The uploaded file is directly transferred to S3 while the user is performing the upload without storing the entire file on disk first.
Configuration
To enable this backend, you must supply the corresponding access credentials and region information using environment variables and specify the bucket name using -s3-bucket, for example:
```
set AWS_ACCESS_KEY_ID=admin
set AWS_SECRET_ACCESS_KEY=secret
set AWS_REGION=us-east-1
tusd.exe -s3-bucket=my-bucket -s3-endpoint=http://10.12.1.19:8333 -hooks-http=http://localhost:8082/tus/hooks -hooks-http-forward-headers=Authorization -hooks-enabled-events=pre-create,post-finish,post-terminate

```
Credentials can also be loaded from a shared credentials file (~/.aws/credentials) as described in the AWS SDK for Go. You still need to declare the AWS_REGION value which isn’t conventionally associated with credentials.

### SeaweedFs configuration

```
set AWS_ACCESS_KEY_ID=admin
set AWS_SECRET_ACCESS_KEY=secret
set S3_BUCKET=my-bucket
weed.exe mini -dir=/data
```