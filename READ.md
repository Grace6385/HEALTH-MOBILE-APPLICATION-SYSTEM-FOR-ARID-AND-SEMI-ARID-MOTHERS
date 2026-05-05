HEALTH MOBILE APPLICATION SYSTEM FOR ARID 
BACHELOR OF INFORMATION TECHNOLOGY
SCHOOL OF COMPUTER AND INFORMARTICS

STUDENT:KINUTHIA GRACE WANJIKU
REGISTRATION NO :CT203/109351/22


Project Overview

The Health Mother Mobile Application is a digital health solution designed to improve maternal care in arid and semi-arid regions.

The application focuses on helping mothers access essential health information, track pregnancy progress, receive medical reminders, and connect with healthcare providers especially in underserved and remote areas.

This project aims to bridge the gap between healthcare services and vulnerable communities through mobile technology.


Key modules

 Module                     Description                                                           
  
 User Management            Secure registration and authentication for mothers and health workers 
 Pregnancy Tracking         Monitor pregnancy stages and receive health tips                      
 Appointment Scheduling     Book and manage clinic visits                                         
 Notifications & Reminders  Alerts for medication, clinic visits             
 Health Education           Access maternal health information (nutrition, care, postnatal)       
 Emergency Support          Quick access to emergency contacts                                    
 Offline Access             View critical information without internet 



Tech Stack

Frontend
Java


Database
SQLit


Project Structure

health mother-app/
│
├── frontend/                # Mobile application
│   ├── screens/             # App screens
│   ├── components/          # Reusable UI components
│   ├── services/            # API calls
│   ├── utils/               # Helper functions
│   └── main.dart / App.js   # Entry point
│
├── backend/                 # Server-side logic
│   ├── controllers/         # Business logic
│   ├── routes/              # API routes
│   ├── models/              # Database models
│   ├── config/              # DB configuration
│   └── server.js            # Entry point
│
└── README.md


 Getting Started

Prerequisites
Node.js (v14+)
npm 
Android Studio / Emulator


Backend Setup

cd backend
npm install


Create a .env file:

PORT=5000
DB_HOST=localhost
DB_USER=root
DB_PASS=your_password
DB_NAME=health_mother_db
JWT_SECRET=your_secret_key

Run backend:

npm run dev


Frontend Setup

cd frontend
java pub get
java run


License

This project has been presented as a final year academic requirement at Meru University of Science and Technology. All rights are reserved by the author.


Releases

No releases published


Contributors 

No contributors


Acknowledgements

Meru University of Science and Technology
Project supervisors MR, Mwenda Gichuru
Healthcare workers supporting maternal healt




