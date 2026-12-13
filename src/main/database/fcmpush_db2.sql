CREATE TABLE ofFcmPushToken (
  ownerJID              VARCHAR(255)    NOT NULL,
  node                  VARCHAR(255)    NOT NULL,
  fcmToken              VARCHAR(2000)   NOT NULL,
  createdDate           BIGINT          NOT NULL,
  CONSTRAINT ofFcmPushToken_pk PRIMARY KEY (ownerJID, node)
);

INSERT INTO ofVersion (name, version) VALUES ('fcmpush', 1);
