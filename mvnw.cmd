<# : batch portion
@REM ----------------------------------------------------------------------------
@REM Licensed to the Apache Software Foundation (ASF) under one
@REM or more contributor license agreements.  See the NOTICE file
@REM distributed with this work for additional information
@REM regarding copyright ownership.  The ASF licenses this file
@REM to you under the Apache License, Version 2.0 (the
@REM "License"); you may not use this file except in compliance
@REM with the License.  You may obtain a copy of the License at
@REM
@REM    http://www.apache.org/licenses/LICENSE-2.0
@REM
@REM Unless required by applicable law or agreed to in writing,
@REM software distributed under the License is distributed on an
@REM "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
@REM KIND, either express or implied.  See the License for the
@REM specific language governing permissions and limitations
@REM under the License.
@REM ----------------------------------------------------------------------------
@echo off
@setlocal

set "WRAPPER_PROPERTIES=%~dp0.mvn\wrapper\maven-wrapper.properties"
set "MVN_URL="
for /f "usebackq tokens=1,* delims==" %%A in ("%WRAPPER_PROPERTIES%") do (
  if "%%A"=="distributionUrl" set "MVN_URL=%%B"
)
if "%MVN_URL%"=="" (
  echo ERROR: distributionUrl not found in %WRAPPER_PROPERTIES%
  exit /b 1
)

for %%F in ("%MVN_URL%") do set "MVN_ZIP_NAME=%%~nxF"
set "MVN_DIST_DIR=%USERPROFILE%\.m2\wrapper\dists\apache-maven-3.9.9"
set "MVN_HOME=%MVN_DIST_DIR%\apache-maven-3.9.9"

if not exist "%MVN_HOME%\bin\mvn.cmd" (
  echo Downloading Apache Maven from %MVN_URL% ...
  if not exist "%MVN_DIST_DIR%" mkdir "%MVN_DIST_DIR%"
  powershell -NoProfile -ExecutionPolicy Bypass -Command ^
    "$ProgressPreference='SilentlyContinue'; [Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12; Invoke-WebRequest -Uri '%MVN_URL%' -OutFile '%MVN_DIST_DIR%\%MVN_ZIP_NAME%'; Expand-Archive -Path '%MVN_DIST_DIR%\%MVN_ZIP_NAME%' -DestinationPath '%MVN_DIST_DIR%' -Force; Remove-Item '%MVN_DIST_DIR%\%MVN_ZIP_NAME%' -Force"
  if errorlevel 1 (
    echo ERROR: Failed to download or extract Maven.
    exit /b 1
  )
)

call "%MVN_HOME%\bin\mvn.cmd" %*
exit /b %ERRORLEVEL%
