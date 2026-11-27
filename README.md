<img width="1683" height="875" alt="Screenshot 2026-11-27 194459" src="https://github.com/user-attachments/assets/57972e60-8ac3-4234-a835-07fb99c4efc2" /># 🍔 FoodExpress – Food Delivery Web App

A full-stack food delivery application where customers browse restaurants, order dishes and track orders. Built with **Java, Spring Boot and MySQL**, with a **Bootstrap, HTML and JavaScript** frontend.

## Features
- Browse 30+ restaurants, each with 10–20 dishes and images
- [Search and filter by cuisine / restaurant]
- [Add to cart and place an order]
- [User registration and login]
- [Order history]
- [Admin: manage restaurants, dishes and orders]

## Tech stack
| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot, Spring Data JPA |
| Database | MySQL 8 |
| Frontend | HTML, CSS, Bootstrap 5, JavaScript |
| Build tool | Maven |

## Project structure
```
food-delivery-app/
├── backend/     Spring Boot application
├── frontend/    HTML, CSS and JS pages
└── database/    SQL schema and sample data
```

## How to run
**Requirements:** JDK 21, Maven, MySQL 8

1. **Clone**
   ```bash
   git clone https://github.com/YOUR-USERNAME/REPO-NAME.git
   cd REPO-NAME
   ```
2. **Database:** create the database and load the SQL file
   ```bash
   mysql -u root -p < [path/to/schema.sql]
   ```
3. **Configure:** set your MySQL username and password in `backend/src/main/resources/application.properties`
4. **Start the backend**
   ```bash
   cd backend
   mvn spring-boot:run
   ```
5. **Start the frontend** (new terminal, from the frontend folder)
   ```bash
   jwebserver -p 5500
   ```
6. Open **http://localhost:5500**

## What I learned
- Designing REST APIs with Spring Boot
- Modelling relational data (restaurants, dishes, orders) in MySQL
- Connecting a JavaScript frontend to a Java backend

## Author
**Sahana Jambagi**
[LinkedIn](www.linkedin.com/in/sahana-jambagi191204) · [GitHub](https://github.com/sahanaJambagi19)
