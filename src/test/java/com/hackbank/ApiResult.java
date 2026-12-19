package com.hackbank;

import com.fasterxml.jackson.databind.JsonNode;

record ApiResult(int status, JsonNode body) {
}
