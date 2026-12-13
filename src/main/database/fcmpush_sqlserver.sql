CREATE TABLE ofFcmPushToken (
  ownerJID              NVARCHAR(255)   NOT NULL,
  node                  NVARCHAR(255)   NOT NULL,
  fcmToken              NVARCHAR(4000)  NOT NULL,
  createdDate           BIGINT          NOT NULL,
  CONSTRAINT ofFcmPushToken_pk PRIMARY KEY (ownerJID, node)
);

INSERT INTO ofVersion (name, version) VALUES ('fcmpush', 1);
