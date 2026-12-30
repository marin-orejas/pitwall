# shellcheck shell=bash disable=SC2034
project=pitwall-3b7b7
region=europe-west1
service=pitwall-api
secret=pitwall-connection
registry_host="$region-docker.pkg.dev"
repository=pitwall
service_account="$service@$project.iam.gserviceaccount.com"
