rootProject.name = "away-days"

include("general-data-service", "user-management-service")
project(":general-data-service").projectDir = file("modules/general-data-service")
project(":user-management-service").projectDir = file("modules/user-management-service")
