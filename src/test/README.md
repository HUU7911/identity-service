
# Identity Service - Testing Documentation

## 1. Overview

This directory contains automated tests for the Identity Service module.

The main purpose of the testing module is to verify business logic, ensure application reliability, detect potential bugs, and maintain the correctness of authentication and authorization operations.

The testing strategy focuses on Unit Testing first, especially the Service layer, before expanding to Repository, Controller, and Integration Testing.

## 2. Testing Technologies

The project uses the following testing technologies:

| Technology | Purpose |
|---|---|
| JUnit 5 | Test case implementation and execution |
| Mockito | Mocking dependencies and isolating business logic |
| AssertJ | Fluent assertions for test results |
| Spring Boot Test | Spring application testing support |
| Spring Test | Testing utilities, including ReflectionTestUtils |
| Maven Surefire | Executing tests during the Maven test lifecycle |

## 3. Test Directory Structure

```text
src
└── test
    └── java
        └── com
            └── api
                └── identity
                    ├── service
                    │   ├── UserServiceTest.java
                    │   ├── RoleServiceTest.java
                    │   ├── PermissionServiceTest.java
                    │   └── AuthenticationServiceTest.java
                    │
                    ├── repository
                    │
                    ├── controller
                    │
                    └── integration
```

### Test Package Responsibilities

| Package | Description |
|---|---|
| service | Tests business logic and service operations |
| repository | Tests database access and repository queries |
| controller | Tests REST API endpoints and HTTP responses |
| integration | Tests interactions between multiple application components |

## 4. Unit Testing Strategy

### 4.1. Service Layer Testing

Service layer testing is the primary testing scope.

Each service is tested independently without connecting to an actual database or starting the entire Spring application context.

Dependencies such as repositories, mappers, password encoders, and external API clients are mocked using Mockito.

#### Services Under Test

**UserServiceTest**

Tests user management operations:

- Create a new user.
- Create an internal staff account.
- Retrieve a user by ID.
- Retrieve a paginated user list.
- Update user information.
- Update user password.
- Delete a user.
- Retrieve authenticated user information.
- Handle users that do not exist.

**RoleServiceTest**

Tests role management operations:

- Create a new role.
- Retrieve role information.
- Retrieve all roles.
- Update role information.
- Delete a role.
- Handle duplicate or invalid roles.

**PermissionServiceTest**

Tests permission management operations:

- Create a new permission.
- Retrieve permission information.
- Retrieve all permissions.
- Update permission information.
- Delete a permission.
- Handle duplicate or invalid permissions.

**AuthenticationServiceTest**

Tests authentication and security operations:

- Authenticate users with valid credentials.
- Reject invalid usernames and passwords.
- Validate JWT tokens.
- Detect expired tokens.
- Detect revoked tokens.
- Logout and invalidate tokens.
- Refresh authentication tokens.
- Authenticate users through Google OAuth.
- Create new users through external identity authentication.

## 5. Test Case Design

Each service test should cover three major scenarios:

### 5.1. Positive Test Cases

Verify that operations work correctly with valid input.

Examples:

- Successfully create a user.
- Successfully authenticate a user.
- Successfully retrieve user information.
- Successfully refresh an authentication token.

### 5.2. Negative Test Cases

Verify that the application handles invalid input and exceptional conditions correctly.

Examples:

- User does not exist.
- Incorrect password.
- Duplicate email address.
- Invalid JWT token.
- Expired authentication token.
- Missing role or permission.

### 5.3. Dependency Interaction Test Cases

Verify that the service interacts with its dependencies correctly.

Examples:

- Repository methods are called with the expected arguments.
- PasswordEncoder encodes passwords correctly.
- Mapper converts entities into response DTOs.
- Revoked tokens are saved in the invalidation repository.
- External identity clients are called with the expected parameters.

## 6. Running Tests

Make sure Java 25 is installed and configured correctly.

Check the Java version:

```bash
java -version
```

Check the Maven Java runtime:

```bash
./mvnw -version
```

### Run All Tests

```bash
./mvnw clean test
```

### Run a Specific Test Class

Run UserService tests:

```bash
./mvnw test -Dtest=UserServiceTest
```

Run RoleService tests:

```bash
./mvnw test -Dtest=RoleServiceTest
```

Run PermissionService tests:

```bash
./mvnw test -Dtest=PermissionServiceTest
```

Run AuthenticationService tests:

```bash
./mvnw test -Dtest=AuthenticationServiceTest
```

### Run a Specific Test Method

```bash
./mvnw test -Dtest=AuthenticationServiceTest#authenticate_Success
```

## 7. Test Execution Reports

Maven Surefire generates test execution reports automatically.

Report directory:

```text
target/surefire-reports/
```

The reports contain:

- Total number of tests.
- Number of successful tests.
- Number of failed tests.
- Number of skipped tests.
- Failure details and stack traces.

## 8. Testing Best Practices

To maintain a consistent testing structure, follow these guidelines:

1. Use descriptive test method names.
2. Follow the Arrange - Act - Assert pattern.
3. Use Mockito to isolate the class under test.
4. Avoid connecting to actual databases in Unit Tests.
5. Test both successful and exceptional scenarios.
6. Verify dependency interactions when necessary.
7. Keep each test independent.
8. Avoid sharing mutable test data between test methods.
9. Do not test private methods directly.
10. Keep test cases aligned with actual business requirements.

### Naming Convention

Use the following naming convention:

```text
methodName_condition_expectedResult
```

Examples:

```java
createUser_Success()
createUser_EmailAlreadyExists_ThrowsException()
authenticate_WrongPassword_ThrowsException()
refreshToken_InvalidToken_ThrowsException()
```

## 9. Testing Roadmap

The testing module will be developed incrementally.

| Phase | Testing Scope | Status |
|---|---|---|
| Phase 1 | UserService Unit Tests | In Progress |
| Phase 2 | RoleService Unit Tests | Planned |
| Phase 3 | PermissionService Unit Tests | Planned |
| Phase 4 | AuthenticationService Unit Tests | Planned |
| Phase 5 | Repository Tests | Planned |
| Phase 6 | Controller Tests | Planned |
| Phase 7 | Integration Tests | Planned |

## 10. Important Notes

- Unit Tests should not require a running MySQL instance.
- External services such as Google OAuth should be mocked.
- JWT signing and validation should use test-specific signing keys.
- Never use production credentials or signing secrets in test cases.
- Test data should be isolated from production data.
- A successful compilation does not necessarily mean all test cases pass.

---

**Testing Objective**

Ensure that the Identity Service provides reliable user management, authentication, authorization, and token management functionality through automated testing.
