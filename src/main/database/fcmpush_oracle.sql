CREATE TABLE ofFcmPushToken (
  ownerJID              VARCHAR2(255)   NOT NULL,
  node                  VARCHAR2(255)   NOT NULL,
  fcmToken              VARCHAR2(2000)  NOT NULL,
  createdDate           INTEGER         NOT NULL,
  CONSTRAINT ofFcmPushToken_pk PRIMARY KEY (ownerJID, node)
);

INSERT INTO ofVersion (name, version) VALUES ('fcmpush', 1);
