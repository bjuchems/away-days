rootProject.name = "away-days"

include("away-days-commons", "general-data-service", "user-management-service")
project(":general-data-service").projectDir = file("modules/general-data-service")
project(":user-management-service").projectDir = file("modules/user-management-service")
project(":away-days-commons").projectDir = file("modules/away-days-commons")
